# Errors Encountered & Resolutions

A running log of real issues encountered while building **Twiggy Genie**, how they were diagnosed, how they were fixed, and how to explain them concisely.

---

## 1. Neon `postgresql://` URI vs Java JDBC (`pgjdbc`) Format

### Symptom
Neon provides a single libpq-style connection string:
```text
postgresql://<user>:<password>@<host>/<db>?sslmode=require&channel_binding=require
```
Spring Boot / `pgjdbc` requires:
- A `jdbc:postgresql://` prefix with explicit port (`:5432`)
- Separate `spring.datasource.username` and `spring.datasource.password`
- No unsupported libpq `channel_binding=require` query parameter

### Fix
Added `DatabaseUrlEnvironmentPostProcessor` (registered in `genie/src/main/resources/META-INF/spring.factories`) to run before `DataSource` and Flyway auto-configuration:
- Auto-loads `.env` via `spring.config.import=optional:file:.env[.properties]`.
- Converts `postgres://` / `postgresql://` URIs (including quoted values and URL-encoded credentials) into `jdbc:postgresql://<host>:<port>/<db>?sslmode=require`.
- Splits credentials on the first `:` (so passwords containing `:` don't break) and URL-decodes them.
- Strips `channel_binding=require` so `pgjdbc` connects cleanly.
- Defaults `sslmode=require` on `*.neon.tech` hosts when omitted.
- Routes `DATABASE_URL_UNPOOLED` to `spring.flyway.*` when provided.
- Never logs URLs or credentials.

Verified with unit tests in `genie/src/test/java/com/twiggy/genie/config/DatabaseUrlEnvironmentPostProcessorTest.java`.

---

## 2. `SQL State: 08001` — `java.net.UnknownHostException` on Neon Hostname

### Error
```text
Error creating bean with name 'flywayInitializer': Unable to obtain connection from database: The connection attempt failed.
SQL State  : 08001
Error Code : 0
Caused by: org.postgresql.util.PSQLException: The connection attempt failed.
Caused by: java.net.UnknownHostException: ep-little-dawn-bos6ryy5.c-11.us-east-2.aws.neon.tech
```

### Root Cause
- **SQL State `08001`** means PostgreSQL's JDBC driver could not establish a connection.
- The deepest cause (`UnknownHostException`) showed the failure happened at **DNS resolution** — before TCP, TLS, authentication, or Flyway even started.
- The active **`Wi-Fi`** adapter's ISP/hotspot DNS servers returned **`RCODE_REFUSED` (`Query refused`)** specifically for `*.neon.tech` subdomains, while regular domains like `google.com` resolved normally.
- An earlier DNS update to `8.8.8.8` / `8.8.4.4` did **not** take effect because it had been applied to **`Local Area Connection`** (a *disconnected* `TAP-Windows Adapter V9` VPN adapter) instead of **`Wi-Fi`**.
- On `Wi-Fi`, **both** IPv4 (`172.20.173.160`) and IPv6 (`2409:40c2:119:dcf2::59`) DNS servers refused the lookup, so both address families had to be updated.

### How It Was Diagnosed
1. Read the deepest `Caused by` in the stack trace → isolated to DNS (`UnknownHostException`).
2. Compared system DNS vs public DNS:
   ```powershell
   Resolve-DnsName "ep-little-dawn-bos6ryy5-pooler.c-11.us-east-2.aws.neon.tech"                 # RCODE_REFUSED
   Resolve-DnsName "ep-little-dawn-bos6ryy5-pooler.c-11.us-east-2.aws.neon.tech" -Server 8.8.8.8 # Resolved!
   ```
3. Tested TCP connectivity directly to Neon's resolved IP on port `5432`:
   ```powershell
   Test-NetConnection -ComputerName 18.225.73.170 -Port 5432 -InformationLevel Quiet # True
   ```
   This proved the firewall/ISP was **not** blocking port `5432`.
4. Inspected active adapters and per-interface DNS settings:
   ```powershell
   Get-NetAdapter
   Get-DnsClientServerAddress | Where-Object { $_.ServerAddresses }
   ```
   Confirmed `Wi-Fi` (`Up`) still pointed to the refusing IPv4 + IPv6 DNS servers, while `Local Area Connection` (`Disconnected`) had `8.8.8.8`.

### Fix
In **Terminal (Admin)**, updated both IPv4 and IPv6 DNS servers on **`Wi-Fi`** to Google/Cloudflare public DNS and flushed the cache:
```powershell
Set-DnsClientServerAddress -InterfaceAlias "Wi-Fi" -ServerAddresses ("8.8.8.8","1.1.1.1","2001:4860:4860::8888","2606:4700:4700::1111")
ipconfig /flushdns
Get-DnsClientServerAddress -InterfaceAlias "Wi-Fi"
```
Verified resolution succeeded (`3.16.87.116`, `3.16.211.108`, `18.225.73.170`).

### Why We Didn't Hardcode the IP
- Managed cloud databases like Neon rotate IPs behind DNS/CNAME load balancers.
- TLS certificate verification (`sslmode=require`) and Neon endpoint routing depend on **SNI (Server Name Indication)** using the hostname.

---

## 3. Dataset Documentation vs Actual Values (`spice_level`)

### Observation
- `twiggy_genie_v1/README.md` documents `spice_level` as `1 to 5`.
- Inspecting `dishes.json` showed actual values ranging from **`0` to `5`**.

### Fix
Set the PostgreSQL check constraint in `V1__init_schema.sql` and validation in `DatasetParser.java` to allow `0..5` instead of `1..5`, preventing seed failures on mild/zero-spice dishes.

---

## 4. Spring Boot 4.x Compatibility Check

### Observation
The initial starter `pom.xml` referenced Spring Boot `4.2.1` (and had a trailing space in `<groupId>com.twiggy </groupId>`).

### Fix
Fixed `<groupId>com.twiggy</groupId>` and pinned Spring Boot `3.5.15` (Java 17) to avoid Spring Boot 4.x breaking changes and Spring AI / MCP starter friction in upcoming milestones.

---

## 5. Hugging Face Inference Providers `HTTP 402 Payment Required`

### Error
```text
LLM provider 'huggingface' returned HTTP 402:
{"error":"Add a card and verify it with 3D Secure to get $0.10 in monthly..."}
```

### Root Cause
Hugging Face's Inference Providers router requires a 3D Secure verified payment card even for the \$0.10/month free credits.

### Fix
Switched `LLM_PROVIDER` in `genie/.env` to Google AI Studio's free tier (**no code changes** thanks to the provider-agnostic OpenAI-compatible client in `LlmProperties.java` + `OpenAiCompatibleLlmClient.java`):
```env
LLM_PROVIDER=gemini
GEMINI_API_KEY=<key>
LLM_MODEL=gemini-3.5-flash-lite
```
*(Chose `gemini-3.5-flash-lite` over Groq free-tier `openai/gpt-oss-120b` because of much higher token throughput: `250K TPM / 500 RPD / 15 RPM` vs `8K TPM / 100 RPD / 10 RPM`.)*

---

## 6. Gemini 3.x `HTTP 400`: Missing `thought_signature` on Multi-Turn Tool Calls

### Error
```text
LLM provider 'gemini' returned HTTP 400:
"Function call is missing a thought_signature in functionCall parts. This is required for tools to work correctly..."
```

### Root Cause
- When calling Gemini 3.x models through Google's OpenAI-compatible endpoint (`/v1beta/openai/chat/completions`), Gemini returns an encrypted `extra_content.google.thought_signature` object on each `delta.tool_calls[i]` item.
- Our client initially rebuilt assistant `tool_calls` using only standard OpenAI fields (`id`, `type`, `function`), dropping `extra_content`.
- On the next turn (after executing `search_restaurants`), Gemini rejected the request with `HTTP 400`.

### Fix
Preserved and round-tripped `extra_content` untouched:
- `LlmClient.java`: added optional `Map<String, Object> extraContent` on `ToolCall`.
- `OpenAiCompatibleLlmClient.java`: captured `extra_content` from both streaming SSE deltas and single-JSON responses.
- `GenieAgentService.java`: echoed `extra_content` back on assistant `tool_calls` when present (automatically omitted for Groq/HF/OpenRouter).
- Verified with unit test in `OpenAiCompatibleLlmClientTest.java` and live multi-step Postman SSE test (`search_restaurants` → `get_menu` → streamed `token` response → `done`).

---

## 7. Frontend `network error` After Complete SSE Reply (`DispatcherType.ASYNC`)

### Symptom
In the React frontend, a chat message streamed the full tool trace and complete assistant answer cleanly, then immediately showed a red **`network error`** banner at the end of the turn.

### Error (caught via `genie/logs/genie-error.log`)
```text
at org.apache.catalina.connector.CoyoteAdapter.asyncDispatch(CoyoteAdapter.java:237)
Caused by: org.springframework.security.authorization.AuthorizationDeniedException: Access Denied
at org.springframework.security.web.access.intercept.AuthorizationFilter.doFilter(AuthorizationFilter.java:99)
Servlet.service() threw exception [Unable to handle the Spring Security Exception because the response is already committed.]
```

### Root Cause
- Our initial `POST /api/chat` (`DispatcherType.REQUEST`) passed `BearerAuthFilter`, ran Gemini + MCP tools, streamed all tokens, and called `emitter.complete()`.
- On `emitter.complete()`, Tomcat performs a **`DispatcherType.ASYNC`** dispatch to finalize the SSE response.
- In Spring Security 6, `AuthorizationFilter` re-runs on `ASYNC`/`ERROR` dispatches, where `OncePerRequestFilter` (`BearerAuthFilter`) does **not** re-run — so `SecurityContext` was empty, Spring threw `Access Denied` on an already-committed response, and Tomcat severed the stream (reported as `network error` in the browser).

### Fix
- `SecurityConfig.java`: added `.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()` while keeping the initial `DispatcherType.REQUEST` strictly bearer-authenticated.
- `ChatController.java`: propagated `requestId` and `userId` from SLF4J MDC into the `genie-chat-*` async worker thread (and cleared them in `finally`) so background agent logs remain correlated with the original HTTP request.

---

## 8. Secrets Hygiene Reminder
- Never commit `.env` or paste real database URLs/passwords into source files, docs, or chats.
- Keep `genie/.gitignore` ignoring `.env` and `.env.*` (except `!.env.example`), and rotate any credential that is accidentally exposed.

---

## 30-Second Interview Summary
> *"When connecting Spring Boot + Flyway to Neon Postgres, I ran into two layers of issues. First, Neon provides a `postgresql://` URI with `channel_binding=require`, which JDBC doesn't accept directly — so I wrote an `EnvironmentPostProcessor` to parse it into a `jdbc:postgresql://` URL with separate credentials before DataSource/Flyway initialized. Second, startup failed with SQL state `08001` caused by `UnknownHostException`. By comparing system DNS against `8.8.8.8` and verifying TCP `5432` was reachable, I traced it to my active `Wi-Fi` adapter's IPv4 and IPv6 DNS servers returning `RCODE_REFUSED` for `*.neon.tech` (an earlier change had only updated a disconnected TAP VPN adapter). Updating both IPv4 and IPv6 DNS on `Wi-Fi` to `8.8.8.8`/`1.1.1.1` and flushing the cache fixed it cleanly without hardcoding IPs or breaking TLS SNI. When integrating Gemini 3.5 Flash-Lite via its OpenAI-compatible endpoint, multi-turn tool calling returned HTTP 400 for a missing `thought_signature` — I fixed it by capturing and round-tripping `extra_content` on streamed `tool_calls`. Finally, our rolling error logs caught a Spring Security 6 `SseEmitter` bug where `DispatcherType.ASYNC` denied completion after the full SSE reply had already streamed; permitting `ASYNC`/`ERROR` dispatches fixed the trailing browser `network error` cleanly."*
