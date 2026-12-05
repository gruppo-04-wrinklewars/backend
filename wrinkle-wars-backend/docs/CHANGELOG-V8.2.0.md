# Wrinkle Wars V8.2.0 — Maintenance and backoffice

Base: V8.1.1 with physical account erasure. The engine, rulebook, CSV catalog, JPA entities and game rules have not changed. No new player features, SQL/Flyway migration, battle recovery, rate limiting or password recovery. The V8.1.1 erasure logic and existing upgrade are retained. V8.2.0 requires no reset; nevertheless back up existing data before startup.

This is a historical V8.2.0 changelog, not the current installation guide or current feature list. See the backend README for the current repository layout.

## Changes

- PostgreSQL concurrency testing: purchase with a balance sufficient for just one pack, duplicate opening of the same pack and daily credit from two concurrent logins. Three new real tests on independent transactions, in addition to existing tests.
- Account erasure: the existing JUnit test now checks tickets, replies, direct/indirect audit records and historical references. No changes to the erasure service.
- API: ProblemDetail errors for invalid data, integrity and locking conflicts, CSRF and certain missing IDs. Existing success payloads remain compatible. Not all possible errors were tested with real HTTP requests.
- CRUD: economic fields, operational timestamps and card type are protected; email/nickname changes go through AccountService; consent, ticket, reply and card statistics tables are protected from generic writes. Textual catalog content remains editable, but creating/deleting models and modifying elder statistics require dedicated procedures, not generic CRUD. Tickets are managed in their dedicated section. OWNER/ADMIN/DEVELOPER hierarchy retained.
- Sessions: rotate ID after login, onboarding and password changes; verify password/role match on each authenticated access; 30-minute inactivity timeout; revoke sessions when the account is missing, inactive or its credentials/role no longer match. Sessions opened before the upgrade require a new login. If an account is deactivated and reactivated without an intervening request, revocation of the old session is not guaranteed. Sessions do not survive restart.
- Cookies: HttpOnly, SameSite=Lax and cookie-only tracking; Secure flag available in the HTTPS profile. Not forced on local HTTP, which must remain usable. No certificate or TLS proxy is included. Docker configuration is local only, not for internet deployment.
- Swagger/OpenAPI: existing dependency retained; login/session/CSRF described; new administrative APIs can be documented by Swagger.
- Administrative pagination: users, history, collections and other tables via `/api/backoffice/data/{table}?page=0&size=30`; tickets and audit through new endpoints with `items`, `page`, `size`, `total`, `totalPages`. Size 1–100. Legacy player list payloads remain unchanged; not every game query has been paginated.
- Administrative dashboard: counts for accounts, owned copies, purchases, challenges, trades, tickets and audit; no new player statistics.
- Audit: combinable actor, operation, table, record and date-range filters; CSV export of the same filters with escaping and spreadsheet formula protection; explicit limit of 10,000 rows, narrow filters for larger exports. Stable date/ID ordering.
- Targeted cleanup: separate administrative query service, remove some unused imports and unused test Flyway dependency; no general rewrite.
- Docker: two Dockerfiles, Compose, Nginx and Spring `docker` profile; services exposed only on localhost. Fixed DB credentials are internal to Compose; no new `.env` or variables for the user to set. Existing external configuration is preserved.

## Startup with Docker Desktop

Open Docker Desktop and a terminal in `wrinkle-wars-backend`.

```powershell
docker compose up --build -d
docker compose ps
docker compose logs -f backend
```

- Game: http://localhost:5173
- Swagger: http://localhost:8080/swagger-ui.html
- API: http://localhost:8080/api

`docker compose down` stops services while retaining the volume. Do not run `docker compose down -v` if data must be retained. The Compose database does not automatically import the existing PostgreSQL database on the computer: it uses its own volume. Do not run local services on ports 5173 and 8080 simultaneously.

## Local verification (Windows)

Start PostgreSQL as described in the original README for development without Docker.

```powershell
.\mvnw.cmd clean test
cd frontend
npm ci
npm run build
```

For integration tests, use a **separate disposable** PostgreSQL database, for example `wrinklewars_erasure_test`. Reuse the test flag from V8.1.1 without introducing application variables:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/wrinklewars_erasure_test"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="postgres"
$env:WW_ERASURE_DB_TEST="true"
.\mvnw.cmd "-Dtest=AccountErasurePostgresTest,ShopConcurrencyPostgresTest" test
Remove-Item Env:WW_ERASURE_DB_TEST
Remove-Item Env:DB_URL
Remove-Item Env:DB_USERNAME
Remove-Item Env:DB_PASSWORD
```

Adjust credentials to the test database already created. Do not use the game database. Also verify the dashboard, CRUD, staff routes, filters and CSV, logout, passwords, sessions, purchases and trades in the browser. Actual concurrency tests for trades and battles were not added in this revision; existing tests and multi-user scenarios still require execution and verification.

## Verification results in the delivery environment

- Java 21 compiler syntax parsing (without dependencies): 138 sources, zero syntax errors.
- TypeScript parsing of JS/JSX: 30 sources, zero syntax errors.
- POM XML, Compose YAML and package-lock JSON parsed successfully.
- Maven: the wrapper could not download its distribution; build and JUnit tests were NOT run.
- npm: incomplete cache; online installation did not complete; Vite build was NOT run.
- Docker/PostgreSQL: unavailable; images, startup, integration and persistence were not verified.

Parsing is not compilation, type checking, testing or application startup. This is a local test candidate, not a certified release.
