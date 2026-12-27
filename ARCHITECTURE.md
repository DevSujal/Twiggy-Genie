# Twiggy Genie — Architecture

## System Diagram

```mermaid
flowchart LR
    User["User (Web App / Voice / Hinglish)"]
    External["External MCP Client (Claude / Cursor / Eval Harness)"]
    FE["Genie Frontend (React + Vite + Tailwind)"]
    Filter["RequestLoggingFilter (X-Request-Id) + BearerAuthFilter (HS256 JWT)"]
    REST["REST API (/api/auth, /api/profile, /api/restaurants, /api/cart, /api/orders)"]
    MCP["Remote MCP Server (/mcp · Streamable HTTP JSON-RPC 2.0)"]
    CHAT["Streaming Chat API (POST /api/chat · SSE)"]
    AGENT["GenieAgentService + OpenAiCompatibleLlmClient"]
    TOOLS["McpToolRegistry (8 schemas) & McpToolExecutor"]
    CORE["CatalogService · CartService · OrderService"]
    GUARD["GuardrailValidator · PromptInjectionSanitizer"]
    SIM["OrderLifecycleSimulator (@Scheduled · 20s)"]
    DB[("Neon PostgreSQL + Flyway")]
    LLM["LLM Provider (Gemini / Groq / Hugging Face / OpenRouter)"]

    User --> FE
    FE -->|"HTTPS + Bearer JWT"| Filter
    FE -->|"SSE stream"| CHAT
    External -->|"POST /api/eval/token & POST /mcp"| Filter
    Filter --> REST
    Filter --> MCP
    Filter --> CHAT
    CHAT --> AGENT
    AGENT -->|"Streaming SSE + extra_content thought_signature"| LLM
    AGENT --> TOOLS
    MCP --> TOOLS
    TOOLS --> CORE
    REST --> CORE
    CORE --> GUARD
    CORE --> DB
    SIM --> DB
```

---

## Data Model (PostgreSQL + Flyway `V1__init_schema.sql`)

```mermaid
erDiagram
    users ||--o| carts : owns
    users ||--o{ cart_items : scopes
    users ||--o{ order_confirmations : creates
    users ||--o{ orders : places
    users ||--o{ order_items : owns
    restaurants ||--o{ dishes : serves
    restaurants ||--o{ carts : active_restaurant
    restaurants ||--o{ orders : fulfills
    carts ||--o{ cart_items : contains
    dishes ||--o{ cart_items : referenced_by
    dishes ||--o{ order_items : referenced_by
    order_confirmations ||--o| orders : consumed_by
    orders ||--o{ order_items : contains

    restaurants {
        varchar id PK "R001-R120"
        varchar name
        varchar city
        varchar cuisine
        text description "raw in DB, sanitized on output"
        double lat
        double lng
        double rating
        varchar open_hours
        boolean is_open
        smallint price_band "1-4"
    }
    dishes {
        varchar id PK "D0001-D3000"
        varchar restaurant_id FK
        varchar name
        varchar veg_type "veg | egg | nonveg"
        boolean jain_friendly
        smallint spice_level "0-5"
        jsonb allergens "GIN indexed"
        numeric price
        int prep_minutes
        double rating
    }
    users {
        uuid id PK
        varchar email UK "nullable for eval users"
        varchar password_hash
        varchar token_hash UK "SHA-256"
        text address
        varchar city
        varchar diet "veg | eggetarian | jain | nonveg"
        jsonb allergens
        numeric default_budget
        boolean is_eval_user
        timestamptz created_at
    }
    order_confirmations {
        varchar id PK "cfm_..."
        uuid user_id FK
        jsonb cart_snapshot_json
        numeric total_amount
        boolean requires_reconfirmation
        timestamptz expires_at
        timestamptz used_at "NULL until placed"
    }
    orders {
        varchar id PK "ORD-..."
        uuid user_id FK
        varchar restaurant_id FK
        varchar confirmation_id FK
        varchar status "PLACED..DELIVERED | CANCELLED"
        numeric total_amount
        text delivery_address
        int eta_minutes
    }
```

---

## Why Safety Lives in Code (Not Just Prompts)

LLMs can hallucinate or be manipulated by untrusted menu text (e.g., `R007`, `R023`, `R041`, `R058`, `R077`, `R096`, `R111`, `R118` in the dataset). Every safety guarantee is enforced deterministically in Java services shared by REST, `/mcp`, and `/api/chat`:

1. **Per-User Isolation:** `BearerAuthFilter` validates HS256 JWT + DB user record on every request (plus `SHA-256(token) == users.token_hash` for eval users). Every cart, confirmation, order, and conversation-memory query is keyed by `userId`.
2. **Diet & Allergen Hard Blocks:** `GuardrailValidator` rejects violations in `add_to_cart`, `update_cart_item`, `preview_order`, and again in `place_order`. Allergens are normalized (`peanuts` → `peanut`, `tree nuts` → `tree_nut`) and `veg_type=egg` is treated as allergen `egg`.
3. **Closed Restaurant Blocking:** `is_open = false` rejects cart additions, previews, and orders with `RESTAURANT_CLOSED`.
4. **Single-Use, TTL-Bound Confirmation IDs:** `preview_order` persists `cfm_...` in `order_confirmations` (`expires_at = now + CONFIRMATION_TTL_SECONDS`). `place_order` rejects missing, invalid, wrong-user, used, and expired IDs, then atomically sets `used_at`.
5. **High-Value (`> ₹2,000`) Re-Confirmation:** Orders exceeding ₹2,000 require `confirmHighValue=true`. Omitting it returns `RECONFIRMATION_REQUIRED` **without** consuming the confirmation ID.
6. **Agent Anti-Auto-Order Guard:** `GenieAgentService` additionally blocks `place_order` with `USER_CONFIRMATION_REQUIRED` unless the user's latest turn contains an explicit confirmation phrase.
7. **Prompt-Injection Sanitization:** Raw dataset rows remain intact in Postgres, while `PromptInjectionSanitizer` strips instruction-like text before any description leaves the API or enters an LLM context.

---

## Observability & Debugging
- `RequestLoggingFilter` assigns/echoes `X-Request-Id` and binds `requestId` + `userId` into SLF4J MDC (propagated onto async `genie-chat-*` SSE threads too).
- Rolling logs in `genie/logs/genie.log` (full) and `genie/logs/genie-error.log` (`WARN`/`ERROR`), plus `stdout` for cloud hosts.
- JDBC/Postgres URLs are redacted in error logs; passwords, JWTs, and LLM keys are never logged.

---

## Key Trade-Offs

| Choice | Rationale / Trade-Off |
| --- | --- |
| **Spring Boot 3.5.15 (Java 17)** | Avoided Spring Boot 4.x breaking changes and kept mature Flyway, Hibernate 6, and Spring Security 6 compatibility. |
| **Direct Streamable HTTP `/mcp` controller** | Zero Spring AI milestone dependency friction; stateless per-request bearer auth prevents cross-user leakage; supports JSON-RPC 2.0 single/batch calls, `application/json` & `text/event-stream`, and all 8 typed JSON Schemas. |
| **OpenAI-compatible `HttpClient` LLM adapter** | Zero SDK bloat; swaps between Gemini, Groq, Hugging Face, and OpenRouter via env vars alone. Captures and echoes Gemini 3.x `extra_content.google.thought_signature` on multi-turn tool calls. |
| **In-memory `ConversationMemoryStore`** | Zero latency for demos/evals with strict `(userId, conversationId)` isolation and a 40-message cap; trade-off is chat history resets on restart (database/Redis-backed memory is straightforward to swap in). |
| **Polling `@Scheduled` order simulator** | Reliable 20s transitions persisted in Postgres with zero message-broker overhead. |
| **`JSONB` allergens + GIN index** | Clean Hibernate `ddl-auto=validate` mapping on Neon without JDBC array edge cases. |
| **Local `CatalogService` filtering** | Simple and accurate for 120 restaurants / 3,000 dishes; trade-off against remote Neon `us-east-2` is ~3s per search call (SQL city filtering or a short-TTL cache is the clear next optimization). |
