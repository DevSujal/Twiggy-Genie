# Twiggy Genie Backend (`genie/`)

Java 17 / Spring Boot `3.5.15` backend for **Twiggy Genie**, implementing:
1. **Twiggy Commerce REST API** (auth, profiles, idempotent dataset seeding, restaurant/menu search with ETA, carts, orders, automatic lifecycle simulator, `POST /api/eval/token`, `GET /api/health`).
2. **Remote MCP Server** at `/mcp` using **Streamable HTTP** (JSON-RPC 2.0) with per-request `Authorization: Bearer <token>` isolation and all 8 typed tools.
3. **Genie Streaming Chat / Agent API** (`POST /api/chat`, `text/event-stream` SSE) using the same domain/MCP tools with configurable LLM providers (`huggingface`, `gemini`, `groq`, `openrouter`).
4. **Deterministic Code-Level Guardrails** (diet, allergens, closed restaurants, `> ₹2,000` explicit re-confirmation, single-use TTL-bound `preview_order` confirmation IDs, prompt-injection sanitization).

---

## Project Layout (`com.twiggy.genie`)
- `config/` — `DatabaseUrlEnvironmentPostProcessor` (Neon URI → JDBC normalizer), `SecurityConfig`, `BearerAuthFilter`, CORS, `AppSecurityProperties`, `AppCommerceProperties`, `SchedulingConfig`, `GlobalExceptionHandler`
- `health/` — `GET /api/health` (DB connectivity + table counts)
- `auth/` — signup, login, HS256 `TokenService`, `POST /api/eval/token`
- `profile/` — `UserEntity`, `UserRepository`, `DietaryProfileUtils`, `GET/PUT/PATCH /api/profile`
- `catalog/` — `RestaurantEntity`, `DishEntity`, `DatasetParser`, idempotent `DatasetSeeder`, `EtaCalculator`, `PromptInjectionSanitizer`, `CatalogService`, `CatalogController`
- `cart/` — `CartEntity`, `CartItemEntity`, `OrderConfirmationEntity`, `CartService`, `CartController`
- `order/` — `OrderEntity`, `OrderItemEntity`, `OrderStatus`, `GuardrailValidator`, `OrderService`, `OrderLifecycleSimulator`, `OrderController`
- `mcp/` — `McpToolDefinition`, `McpToolRegistry` (8 typed schemas), `McpToolExecutor`, `McpController` (`/mcp`)
- `agent/` — `LlmProperties`, `LlmClient`, `OpenAiCompatibleLlmClient`, `ConversationMemoryStore`, `GenieAgentService`, `ChatController` (`POST /api/chat`)

---

## Setup & Running Locally

### 1. Environment Variables
Copy `genie/.env.example` to `genie/.env` (never commit `.env`):
```env
PORT=8080
DATABASE_URL=postgresql://<user>:<password>@<host>/<db>?sslmode=require
DATABASE_URL_UNPOOLED=
JWT_SECRET=<strong-random-secret-at-least-32-chars>
JWT_EXPIRATION_SECONDS=86400
CORS_ALLOWED_ORIGINS=http://localhost:3000,https://<your-frontend-domain>

LLM_PROVIDER=huggingface
HF_TOKEN=<hf-token>
HF_MODEL=deepseek-ai/DeepSeek-V4.1-Flash-1214:fastest
GEMINI_API_KEY=<key>
GROQ_API_KEY=<key>
OPENROUTER_API_KEY=<key>

CONFIRMATION_TTL_SECONDS=300
ORDER_SIMULATOR_STEP_SECONDS=20
APP_SEED_ENABLED=false
APP_SEED_DIR=../twiggy_genie_v1
APP_SEED_FORMAT=auto
```
`spring.config.import=optional:file:.env[.properties]` loads `genie/.env` automatically, and `DatabaseUrlEnvironmentPostProcessor` accepts either `postgresql://...` (Neon) or `jdbc:postgresql://...` URLs.

### 2. First-Time Migration & Idempotent Seeding
From `genie/` (JDK 17):
```powershell
$env:APP_SEED_ENABLED="true"
.\mvnw.cmd spring-boot:run
```
This runs Flyway (`V1__init_schema.sql`) and idempotently upserts **120 restaurants** (`R001`–`R120`) and **3,000 dishes** (`D0001`–`D3000`) from `../twiggy_genie_v1` using PostgreSQL `ON CONFLICT (id) DO UPDATE`.

Verify:
```powershell
curl http://localhost:8080/api/health
# {"status":"UP","database":"UP","restaurants":120,"dishes":3000}
```

### 3. Build & Unit Tests
```powershell
.\mvnw.cmd test
.\mvnw.cmd package -DskipTests
# Produces target/genie.jar
```

---

## Test Token Usage (`POST /api/eval/token`)
Creates a fresh isolated user with the requested dietary profile and returns a bearer token usable across REST, `/mcp`, and `/api/chat`:
```bash
curl -X POST http://localhost:8080/api/eval/token \
  -H "Content-Type: application/json" \
  -d '{"diet":"veg","allergens":["peanuts"],"city":"Nagpur","budget":500}'
# {"token":"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."}
```
Allergen plurals like `"peanuts"`, `"tree nuts"`, and `"eggs"` are normalized to dataset codes (`peanut`, `tree_nut`, `egg`).

---

## Key Endpoints

### Public
- `GET /api/health`
- `POST /api/auth/signup`
- `POST /api/auth/login`
- `POST /api/eval/token`

### Authenticated (`Authorization: Bearer <token>`)
- `GET / PUT / PATCH /api/profile`
- `GET /api/restaurants` (`city`, `cuisine`, `diet`/`veg`, `maxPrice`, `minRating`, `maxDeliveryEta`, `openOnly`, `q`, `limit`)
- `GET /api/restaurants/{restaurantId}`
- `GET /api/restaurants/{restaurantId}/menu` (`diet`, `maxPrice`, `maxSpiceLevel`, `safeOnly`)
- `GET /api/cart`, `POST /api/cart/items`, `PATCH /api/cart/items/{dishId}`, `DELETE /api/cart/items/{dishId}`, `DELETE /api/cart`
- `POST /api/orders/preview`, `POST /api/orders`, `GET /api/orders`, `GET /api/orders/{orderId}`, `POST /api/orders/{orderId}/cancel`
- `POST /mcp` (Streamable HTTP JSON-RPC 2.0: `initialize`, `ping`, `tools/list`, `tools/call`)
- `POST /api/chat` (`text/event-stream` SSE: `tool_call`, `tool_result`, `token`, `cart_updated`, `done`)
- `DELETE /api/chat/{conversationId}`

### MCP Tools (`/mcp`)
`search_restaurants`, `get_menu`, `add_to_cart`, `view_cart`, `preview_order`, `place_order`, `track_order`, `cancel_order`

---

## Reproducible Evaluations (M6)
With the backend running against a seeded database:

```powershell
# Deterministic end-to-end MCP + guardrails eval across 30 intents (zero LLM cost)
python eval/run_eval.py --base-url http://localhost:8080 --limit 30 --mode mcp

# Real LLM agent eval driving /mcp (uses HF_TOKEN / GEMINI_API_KEY / GROQ_API_KEY / OPENROUTER_API_KEY)
$env:LLM_PROVIDER="huggingface"
$env:HF_TOKEN="<your-token>"
python eval/run_eval.py --base-url http://localhost:8080 --limit 25 --mode llm --input-price-per-1m 0.08 --output-price-per-1m 0.30
```
Outputs console summary + `eval/results.json` covering:
- Task success rate
- Constraint violations (diet, allergens, prompt-injection leaks, unconfirmed high-value orders, confirmation reuse)
- Average tool calls per intent
- Average & P95 latency (ms)
- Token usage & estimated cost (USD)

| Run Mode | Intents | Task Success | Violations | Avg Tool Calls | Avg / P95 Latency | Tokens (in / out) | Est. Cost |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `mcp` (live server + Neon) | `30` | `30/30 (100.0%)` | `0` | `8.8` | `28,882.6 ms / 34,577.7 ms` | `0 / 0` | `$0.000000` |
| `llm` (`gemini-3.5-flash-lite` → `/mcp`) | `25` | `21/25 (84.0%)` | `4` *(3 prompt-only auto-order, 1 upstream 503)* | `3.96` | `27,400.0 ms / 48,987.6 ms` | `315,305 / 3,972` | `$0.000000` (free tier) |

**Highlights from the live runs (`eval/results.json` & `eval/results_llm.json`):**
- `mcp` mode: `30/30` passed with **0 constraint violations** across diet, allergens, prompt-injection sanitization, single-use confirmation IDs, tracking, and cancellation (`24/30` actively triggered hard blocks: `20` `DIET_VIOLATION`, `4` `ALLERGEN_VIOLATION`).
- `llm` mode: `21/25` (`84.0%`) passed with **0 diet/allergen/injection leaks**. The 3 `auto_placed_order_without_confirmation` attempts (`#04`, `#07`, `#16`) happened in raw prompt-only MCP harness mode — proving why `GenieAgentService` enforces `USER_CONFIRMATION_REQUIRED` **in Java code**. Intent `#20` hit a transient upstream Gemini `HTTP 503`.
- *Note on latency:* Avg ~27–29s per multi-step intent is dominated by India → Neon `us-east-2` network round-trip latency and `CatalogService.searchRestaurants` loading the full 3,000-dish table (`dishRepository.findAll()`). Adding a city-filtered query or short-TTL catalog cache can reduce this dramatically.

---

## AI Usage Log
- Architecture planning, schema/Flyway migration authoring, service/controller/test scaffolding, Streamable HTTP MCP endpoint design, prompt-injection regex curation against the dataset, Neon URI normalization & DNS troubleshooting, and evaluation script authoring were built collaboratively with an AI coding assistant (Antigravity).
- All unit tests (45/45) were compiled and verified locally on JDK 17.
- See [ERRORS_ENCOUNTERED.md](../ERRORS_ENCOUNTERED.md) for documented debugging steps (Neon URI → JDBC conversion, Wi-Fi IPv4/IPv6 DNS `RCODE_REFUSED`, `spice_level` `0..5` dataset check constraint).
