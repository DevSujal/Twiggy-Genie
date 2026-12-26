# Twiggy Genie Backend Architecture

## System Overview

```mermaid
flowchart LR
    Client["Genie Frontend / Eval Harness / MCP Client"]
    Auth["BearerAuthFilter + TokenService (HS256 JWT)"]
    Rest["REST Controllers (/api/auth, /api/profile, /api/restaurants, /api/cart, /api/orders)"]
    Mcp["MCP Streamable HTTP (/mcp)"]
    Chat["Chat SSE Controller (POST /api/chat)"]
    Agent["GenieAgentService + OpenAiCompatibleLlmClient"]
    Tools["McpToolRegistry & McpToolExecutor"]
    Domain["Domain Services + GuardrailValidator + PromptInjectionSanitizer"]
    Sim["OrderLifecycleSimulator (@Scheduled)"]
    DB[("PostgreSQL (Neon) + Flyway")]
    LLM["External LLM Provider (HF / Gemini / Groq / OpenRouter)"]

    Client -->|"HTTPS + Bearer JWT"| Auth
    Auth --> Rest
    Auth --> Mcp
    Auth --> Chat
    Chat --> Agent
    Agent -->|"Streaming SSE"| LLM
    Agent --> Tools
    Mcp --> Tools
    Tools --> Domain
    Rest --> Domain
    Sim --> DB
    Domain --> DB
```

---

## Data Model

```mermaid
erDiagram
    users ||--o| carts : owns
    users ||--o{ cart_items : scopes
    users ||--o{ order_confirmations : creates
    users ||--o{ orders : places
    users ||--o{ order_items : owns
    restaurants ||--o{ dishes : serves
    restaurants ||--o{ carts : active_cart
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
        jsonb allergens
        numeric price
        int prep_minutes
        double rating
    }
    users {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar token_hash UK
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

## Defense-in-Depth Guardrails (M5)

Every guardrail is enforced deterministically in Java (`GuardrailValidator` & `PromptInjectionSanitizer`), **never** relying on LLM prompts alone:

1. **Per-User Isolation:** `BearerAuthFilter` resolves `Authorization: Bearer <token>` on every REST, `/mcp`, and `/api/chat` call and binds `AuthenticatedUser(userId)`. Every repository query on carts, confirmations, orders, and conversation memory filters explicitly by `userId`. Eval users also verify `SHA-256(token) == users.token_hash`.
2. **Diet & Allergen Hard Blocks:** Checked in `add_to_cart`, `update_cart_item`, `preview_order`, and re-checked again in `place_order` against the user's live profile (handles plural normalization such as `peanuts` → `peanut` and treats `veg_type=egg` as allergen `egg`).
3. **Closed Restaurant Blocking:** Restaurants with `is_open = false` cannot accept cart additions, previews, or orders (`RESTAURANT_CLOSED`).
4. **Single-Use TTL Confirmation IDs:** `preview_order` persists `order_confirmations` (`cfm_...`) with `expires_at = now + CONFIRMATION_TTL_SECONDS`. `place_order` rejects missing, invalid, wrong-user, used, and expired IDs, then atomically marks `used_at = now`.
5. **High-Value (`> ₹2,000`) Re-Confirmation:** Orders exceeding ₹2,000 require `confirmHighValue=true` on `place_order`. If omitted, `RECONFIRMATION_REQUIRED` is returned **without** consuming the confirmation ID so the user can explicitly re-confirm.
6. **Agent Anti-Auto-Order Guard:** `GenieAgentService` additionally blocks `place_order` whenever the user's current turn does not contain an explicit confirmation signal (`USER_CONFIRMATION_REQUIRED`).
7. **Prompt-Injection Sanitization:** Raw dataset descriptions remain untouched in PostgreSQL (preserving exact seed parity), while `PromptInjectionSanitizer` strips instruction-like phrases before any description leaves `CatalogService`, `CartService`, or `OrderService`.

---

## Key Trade-Offs & Design Choices

| Decision | Trade-Off / Rationale |
| --- | --- |
| **Spring Boot 3.5.15 (Java 17)** | Avoided Spring Boot 4.x breaking changes while keeping full JDK 17 LTS support and battle-tested Flyway/Hibernate/Security compatibility. |
| **Direct Streamable HTTP `/mcp` controller** | Zero dependency/milestone conflicts with Spring AI MCP starters; stateless per-request bearer auth guarantees zero cross-user session leakage; supports JSON-RPC 2.0 single/batch requests plus JSON/SSE negotiation and all 8 typed JSON Schemas. |
| **OpenAI-compatible `HttpClient` LLM adapter** | Zero external SDK bloat; switching between Hugging Face Inference Providers, Gemini, Groq, and OpenRouter requires only env vars. |
| **In-memory `ConversationMemoryStore`** | Simple and zero-latency for demos/evals with strict `(userId, conversationId)` isolation and a 40-message window; trade-off is chat history resets on server restart (can be swapped for Postgres/Redis later). |
| **Polling `@Scheduled` order simulator** | Predictable 20s state transitions (`PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED`) persisted in Postgres with zero message-broker overhead; single-instance friendly. |
| **`JSONB` allergens column + GIN index** | Clean Hibernate 6 validation (`ddl-auto=validate`) and straightforward PostgreSQL indexing without JDBC array-type edge cases on Neon. |
| **Zero-dep HS256 JWT (`TokenService`)** | Avoids extra JWT library churn/CVEs while implementing standard RFC 7519 HS256 signing, `alg` allowlist check, expiry validation, and constant-time HMAC verification. |
