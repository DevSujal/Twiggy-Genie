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

## 5. Secrets Hygiene Reminder
- Never commit `.env` or paste real database URLs/passwords into source files, docs, or chats.
- Keep `genie/.gitignore` ignoring `.env` and `.env.*` (except `!.env.example`), and rotate any credential that is accidentally exposed.

---

## 30-Second Interview Summary
> *"When connecting Spring Boot + Flyway to Neon Postgres, I ran into two layers of issues. First, Neon provides a `postgresql://` URI with `channel_binding=require`, which JDBC doesn't accept directly — so I wrote an `EnvironmentPostProcessor` to parse it into a `jdbc:postgresql://` URL with separate credentials before DataSource/Flyway initialized. Second, startup failed with SQL state `08001` caused by `UnknownHostException`. By comparing system DNS against `8.8.8.8` and verifying TCP `5432` was reachable, I traced it to my active `Wi-Fi` adapter's IPv4 and IPv6 DNS servers returning `RCODE_REFUSED` for `*.neon.tech` (an earlier change had only updated a disconnected TAP VPN adapter). Updating both IPv4 and IPv6 DNS on `Wi-Fi` to `8.8.8.8`/`1.1.1.1` and flushing the cache fixed it cleanly without hardcoding IPs or breaking TLS SNI."*
