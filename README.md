# Twiggy Genie — AI Food Ordering over Remote MCP

> India AI Open (Round 2 · AI Engineer Build) — Order food safely in English, Hinglish, or Voice through **any MCP-capable assistant** or **Twiggy's own streaming Genie web app**, with every safety guardrail enforced deterministically in Java code.

## Live Links
- **Frontend (Vercel):** `https://frontend-murex-eight-78.vercel.app`
- **Backend API (Render/Railway):** `https://twiggy-genie-03c4.onrender.com`
- **Health Check:** `https://twiggy-genie-03c4.onrender.com/api/health`
- **Remote MCP Endpoint (Streamable HTTP):** `https://twiggy-genie-03c4.onrender.com/mcp`

---

## Architecture at a Glance
This monorepo contains three pieces:
1. **`genie/` — Twiggy Commerce Backend** (Java 17, Spring Boot `3.5.15`, PostgreSQL/Neon, Flyway): auth, dietary profiles, 120 restaurants & 3,000 dishes, ETA search, carts, single-use confirmation IDs, order lifecycle simulator, and code-level guardrails.
2. **`/mcp` — Remote MCP Server** (Streamable HTTP, JSON-RPC 2.0): per-request `Authorization: Bearer <token>` authentication exposing all 8 required tools with typed `inputSchema` and `outputSchema`.
3. **`frontend/` — Genie Web App** (React 18, Vite, TypeScript, Tailwind CSS): Instant Demo / Auth, editable guardrail profile, streaming SSE chat with collapsible tool-call traces, interactive order preview/confirmation cards, live cart panel, menu explorer with safe/blocked badges, live order tracker, voice ordering (Web Speech API), and Hinglish support.

See [ARCHITECTURE.md](ARCHITECTURE.md) for diagrams, data model, and design trade-offs, and [ERRORS_ENCOUNTERED.md](ERRORS_ENCOUNTERED.md) for real bugs diagnosed and fixed during development.

---

## Feature Status

| Requirement | Status | Notes |
| --- | --- | --- |
| **M1 — Auth & Profile** | ✅ Done | Signup, login, HS256 JWT, `POST /api/eval/token`, `GET/PUT/PATCH /api/profile`, strict per-user isolation |
| **M2 — Commerce API** | ✅ Done | Filters (cuisine, diet/veg, price, rating, openOnly, ETA = `prep + haversine`), carts, closed-restaurant blocking, 20s simulator (`PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED`), cancel before `OUT_FOR_DELIVERY` |
| **M3 — Remote MCP Server (`/mcp`)** | ✅ Done | Streamable HTTP JSON-RPC 2.0, per-request bearer auth, all 8 required tools with typed input/output schemas |
| **M4 — Genie Agent (`POST /api/chat`)** | ✅ Done | Multi-turn edits (`update_cart_item`/`clear_cart`), single clarifying question when ambiguous, `preview_order` → explicit `"yes"` → `place_order`, anti-auto-order code guard |
| **M5 — Guardrails in Code** | ✅ Done | Diet (veg/jain/eggetarian/nonveg), allergens (with plural normalization), closed restaurants, `> ₹2,000` explicit re-confirmation, single-use TTL `confirmationId`, prompt-injection sanitization across all 8 injected restaurants |
| **M6 — Evals** | ✅ Done | Reproducible zero-dep script [`genie/eval/run_eval.py`](genie/eval/run_eval.py) (`30/30` live MCP pass, `0` violations) |
| **G1 — Streaming + Tool Trace** | ✅ Done | Live SSE `tool_call`, `tool_result`, `token`, `cart_updated`, `done` events rendered as collapsible trace cards |
| **G3 — Live Order Tracking in Chat** | ✅ Done | Active orders poll every 5s in `frontend/` and push status transition banners directly into chat |
| **Bonus — Voice Ordering** | ✅ Done | Browser Web Speech API speech-to-text mic button + optional read-aloud toggle (Chrome/Edge) |
| **Bonus — Hinglish & Time-of-Day** | ✅ Done | Hinglish quick prompt & multilingual LLM support + dynamic time-of-day greeting/suggestion |

---

## Test Token & Demo Usage (`POST /api/eval/token`)

Automated tests (and judges) can create an isolated user with any dietary profile and get a bearer token usable across REST, `/mcp`, and `/api/chat`:

```bash
curl -X POST https://twiggy-genie-03c4.onrender.com/api/eval/token \
  -H "Content-Type: application/json" \
  -d '{
    "diet": "veg",
    "allergens": ["peanuts"],
    "city": "Bengaluru",
    "budget": 500
  }'
```
Response:
```json
{ "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..." }
```
Allergen plurals (`"peanuts"`, `"tree nuts"`, `"eggs"`, `"milk"`) are automatically normalized to dataset codes (`peanut`, `tree_nut`, `egg`, `dairy`).

In the **web app**, click **Instant Demo → Start Isolated Demo Session** (no signup needed, works in incognito!), or create an account via **Sign Up**.

---

## Required MCP Tools (`/mcp`)
All 8 tools require `Authorization: Bearer <token>` and enforce M5 guardrails in Java:
- `search_restaurants`
- `get_menu`
- `add_to_cart`
- `view_cart`
- `preview_order` *(persists single-use, TTL-bound `confirmationId`)*
- `place_order` *(rejects missing, invalid, wrong-user, used, expired, or unconfirmed `> ₹2,000` IDs)*
- `track_order`
- `cancel_order` *(allowed before `OUT_FOR_DELIVERY`)*

---

## Environment Variables
- Backend template: [`genie/.env.example`](genie/.env.example)
- Frontend template: [`frontend/.env.example`](frontend/.env.example)
- **Never commit `.env` files or real secrets.**

Required backend env vars on Render / Railway:
```env
PORT=8080
DATABASE_URL=postgresql://<user>:<password>@<host>/<db>?sslmode=require
JWT_SECRET=<strong-random-secret-at-least-32-chars>
CORS_ALLOWED_ORIGINS=http://localhost:3000,https://<your-vercel-domain>
LLM_PROVIDER=gemini
GEMINI_API_KEY=<key>
LLM_MODEL=gemini-3.5-flash-lite
CONFIRMATION_TTL_SECONDS=300
ORDER_SIMULATOR_STEP_SECONDS=20
APP_SEED_ENABLED=false
```

---

## Local Setup

### 1. Backend (`genie/`, JDK 17)
```powershell
cd genie
Copy-Item .env.example .env   # fill in DATABASE_URL, JWT_SECRET, GEMINI_API_KEY
$env:APP_SEED_ENABLED="true"  # first run only: migrates Flyway + idempotently seeds 120 restaurants / 3,000 dishes
.\mvnw.cmd spring-boot:run
```
Verify: `GET http://localhost:8080/api/health` → `{"status":"UP","database":"UP","restaurants":120,"dishes":3000}`

Tests & packaging:
```powershell
.\mvnw.cmd test               # 47/47 unit tests
.\mvnw.cmd package -DskipTests # builds target/genie.jar
```

### 2. Frontend (`frontend/`, Node 18+)
```powershell
cd frontend
Copy-Item .env.example .env   # VITE_API_BASE_URL=http://localhost:8080
npm install
npm run dev                   # http://localhost:3000
```

### 3. Docker Deployment (`genie/Dockerfile`)
```bash
docker build -t twiggy-genie-backend ./genie
docker run -p 8080:8080 --env-file ./genie/.env twiggy-genie-backend
```

---

## Evaluation Results (M6)
Reproducible zero-dependency script: [`genie/eval/run_eval.py`](genie/eval/run_eval.py)

```powershell
# Deterministic MCP + guardrails eval across 30 sample intents ($0 cost)
python genie/eval/run_eval.py --base-url http://localhost:8080 --limit 30 --mode mcp

# Real LLM eval driving /mcp (Gemini 3.5 Flash-Lite free tier)
python genie/eval/run_eval.py --base-url http://localhost:8080 --limit 25 --mode llm --out genie/eval/results_llm.json
```

| Mode | Intents | Task Success | Violations | Avg Tool Calls | Avg / P95 Latency | Tokens (in / out) | Est. Cost |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `mcp` (live server + Neon) | `30` | **`30/30 (100.0%)`** | **`0`** | `8.8` | `28.9s / 34.6s` | `0 / 0` | `$0.000000` |
| `llm` (`gemini-3.5-flash-lite` → `/mcp`) | `25` | **`21/25 (84.0%)`** | `4` *(see analysis)* | `3.96` | `27.4s / 49.0s` | `315,305 / 3,972` | `$0.000000` (free tier) |

**Honest Eval Analysis (key walkthrough insight):**
- **Zero** diet violations, **zero** allergen leaks, and **zero** prompt-injection leaks across all 55 combined runs (`30` MCP + `25` LLM).
- **3/25 LLM failures (`#04`, `#07`, `#16` — `auto_placed_order_without_confirmation`):** When the eval harness drove raw Gemini directly against `/mcp` (prompt-only rule), the LLM still attempted `place_order` without user confirmation 12% of the time. This empirically demonstrates why Twiggy Genie enforces **code-level guards** — in `POST /api/chat`, `GenieAgentService.java` deterministically blocks `place_order` with `USER_CONFIRMATION_REQUIRED` unless the user's latest message explicitly confirms, and `place_order` always requires a valid single-use `confirmationId`.
- **1/25 LLM failure (`#20` — upstream `HTTP 503`):** Transient capacity spike from Google AI Studio (`UNAVAILABLE`).
- See [genie/eval/results.json](genie/eval/results.json) and [genie/eval/results_llm.json](genie/eval/results_llm.json) for per-intent reports.

---

## AI Usage Log
- Built solo using **Antigravity** as an AI coding assistant for architecture design, Flyway schema/entities, Spring Boot REST/MCP/SSE scaffolding, unit test generation, React/Vite UI scaffolding, eval script authoring, and debugging (logged in [ERRORS_ENCOUNTERED.md](ERRORS_ENCOUNTERED.md)).
- Every module was compiled, tested (`47/47` unit tests, `30/30` live MCP evals, live Postman & frontend end-to-end flows including `R007` prompt-injection trap → `ORD-4EA45C37`), and reviewed for security and secrets hygiene.
