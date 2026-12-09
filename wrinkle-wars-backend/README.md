# Wrinkle Wars — Backend

Java 21 · Spring Boot 4.1.2 · Spring Security · Spring Data JPA · PostgreSQL 17 · Springdoc OpenAPI 3.2.0.

This repository contains the server-side application, persistence model, authoritative gameplay rules, REST API, automated tests and backend technical documentation. React is maintained in the separate [frontend repository](https://github.com/gruppo-04-wrinklewars/frontend). The [integration repository](https://github.com/gruppo-04-wrinklewars/wrinkle-wars) pins the compatible backend, frontend and marketing revisions and provides the complete Docker Compose stack and ZIP packaging workflow.

**Functional baseline:** commit [f6b2f5b](https://github.com/gruppo-04-wrinklewars/backend/tree/f6b2f5bbae799f0c63ab3fbdfb21afb23d541980), validated on 9 December 2026. Documentation-only revisions may follow that baseline. Player-facing content and error messages are Italian; technical documentation and API identifiers are English. The OpenAPI contract version is 8.4.0 (not a release tag).

## 1. Start the backend locally

Run these commands from the **wrinkle-wars-backend** directory (inside the backend repository). For the complete playable application, follow the integration README instead.

~~~powershell
docker compose config --quiet
docker compose up --build -d
docker compose ps
docker compose logs --tail=100 backend
~~~

Docker Desktop must be running with Linux containers. The backend-only stack starts PostgreSQL, Mailpit and the Spring Boot application. It does not start React. The database is on the internal Compose network; the backend and Mailpit bind to loopback.

| Service | Address |
| --- | --- |
| Backend / API | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Mailpit capture inbox | http://localhost:8025 |
| PostgreSQL (inside Compose) | db:5432 / wrinklewars |

Verify readiness after startup: the public catalog contains the 80 original models on a fresh database; the public publications include the 228 original FAQ; the enabled Base packs are available. Staff changes may alter the counts on existing databases.

The staff file is mounted read-only and excluded from the Docker build context. The tracked file contains authorized **demonstration** credentials, which are public and must never be treated as production secrets. By default initial staff onboarding applies. To enable fixed credentials only for an isolated local demonstration:

~~~powershell
$env:WW_DEMO_FIXED_STAFF = 'true'
docker compose up --build -d
~~~

See [DEMO-FIXED-STAFF.md](docs/DEMO-FIXED-STAFF.md). Fixed mode can replace bootstrap-account credentials on startup, disables email/password edits and recovery for those fixed identities and does not undo previous changes when disabled. Do not enable it on a live or shared database. Never commit real passwords, API keys, a populated .env, private credential assertions or database backups.

To stop without removing data, use **docker compose down**. Do not use **down -v** unless you intentionally want to delete that project's data and have a verified backup. Do not start the backend-only stack alongside the complete stack on the same host ports.

## 2. Run without the application container

Use Java 21, the included Maven Wrapper, and a dedicated PostgreSQL 17 database. The application defaults to a local database; the Docker profile uses the db service. Set explicit local connection settings when running Java directly.

~~~powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/wrinklewars'
$env:DB_USERNAME = 'postgres'
$env:DB_PASSWORD = '<your-local-database-password>'
.\mvnw.cmd spring-boot:run
~~~

On Linux/macOS use ./mvnw. Configure the local staff fixture before startup; see [local configuration](docs/CONFIGURAZIONE-LOCALE.md). In direct execution use a private, explicitly configured email provider or leave recovery delivery disabled; Docker Compose selects Mailpit by default. Never assume a direct run and a Compose run share the same database.

## 3. Project architecture

~~~text
wrinkle-wars-backend/
  pom.xml                         Java 21 / Maven dependencies
  Dockerfile, compose.yaml        Local backend stack
  src/main/java/com/wrinklewars/
    config/                       Startup, seeds, HTTP and game configuration
    controllers/                  REST boundary
    dto/                          Typed request and response contracts
    entities/                     JPA persistence model
    repositories/                 Database queries and locking
    services/                     Transactions, validation and business policies
    security/                     Session identity, CSRF, remembered devices
    engine/                       Deterministic BaseGameEngine and reward-slot policy
  src/main/resources/             Configuration, catalog assets, email templates
  src/test/java/                  JUnit and isolated PostgreSQL integration tests
  src/test/load/                  HTTP load, trade and restart scenarios
  tools/                          Reviewed artwork preparation and Python tests
  docs/                           Technical contracts and player rulebook
~~~

Controllers map HTTP requests to services; DTOs provide explicit contracts. Services own multi-row validation, transactions, locks, authorization and economy changes. JPA entities model state, constraints and accessors; repositories encapsulate queries and locking. The engine is deterministic from the input card snapshots and seed and does not depend on Spring or PostgreSQL. Do not move game logic into the frontend or bypass service transactions through generic database CRUD.

Core invariants: distinct starter cards; no negative credit balance; one-time pack opening; atomic card transfers; immutable battle snapshots and persisted results; ownership-scoped reads; same-day reward deduplication; role-aware audited administrative mutations.

## 4. API and authentication

Start with Swagger UI and the generated OpenAPI JSON. The HTTP boundary uses cookie sessions and CSRF, not client-side role decisions. Most game endpoints require an active, eligible account. Read the token with **GET /api/auth/csrf**, keep the session cookie and send **X-CSRF-TOKEN** on writes. Refresh the token after authentication when required.

- Registration: **POST /api/auth/register** with email, displayName, password and optional name/surname. Email/nickname unique, email up to 254 characters, names up to 80, passwords at least 8 characters and at most 72 UTF-8 bytes. No policy-version endpoint or mandatory acknowledgement fields. New accounts receive 15 distinct active elders, Starter del Tramonto, three unopened MEMORIES packs and zero credits.
- Sessions: **POST /api/auth/login**, **GET /api/auth/me**, **POST /api/auth/logout**. Ordinary sessions expire after 30 minutes idle; optional Remember me issues a player-only 30-day HttpOnly device cookie. Logout revokes the current device. Credential and account-state changes revoke applicable sessions/devices.
- Account recovery: **POST /api/auth/forgot-password**, **POST /api/auth/reset-password**; a generic request response and single-use 15-minute link. Reset revokes prior sessions. Mailpit is local capture only. See [Password recovery](docs/PASSWORD-RESET.md) for CSRF, proxy trust, provider configuration and limits.

| Area | Canonical endpoints |
| --- | --- |
| Public | GET /api/cards, /api/packs, /api/rules, /api/game-modes, /api/public/publications, /api/public/maintenance |
| Dashboard | GET /api/dashboard, /api/credits, /api/streak, /api/profile/stats |
| Collection | GET /api/collection |
| Decks | GET/POST /api/decks; GET/PUT/PATCH/DELETE /api/decks/{id}; POST /api/decks/validate |
| Shop | POST /api/packs/{id}/buy; GET /api/inventory/packs; POST /api/inventory/packs/{id}/open |
| Challenges | POST /api/challenges, /api/challenges/automatic, /api/challenges/{id}/accept, /reject, /cancel; GET /api/challenges/{id}/progress |
| Battles | GET /api/battles/history; GET /api/matches/{id} |
| Trades | GET /api/users/{id}/tradable-cards; GET/POST /api/trades; GET /api/trades/{id}; POST /api/trades/{id}/accept, /reject, /cancel |
| Notifications | GET /api/notifications, /api/notifications/unread-count; PATCH /api/notifications/{id}/read, /unread; PATCH /api/notifications/read-all |
| Backoffice | /api/backoffice/...; dedicated validated writes, paginated reads and CSV exports |

The seven BE-92 aliases are removed: GET /api/shop/packs, /api/shop/collection, /api/my-decks and /api/matches; POST /api/shop/purchase, /api/trades/{id}/decline and /api/challenges/{id}/decline. Match detail **GET /api/matches/{id} remains supported**. Pack purchases use the catalog pack model ID; opening uses the purchased instance ID. Do not confuse card model IDs with owned card instance IDs or subtype IDs.

See [API contracts](docs/API_CONTRACTS.md), [canonical migration](docs/LEGACY_ENDPOINT_MIGRATION.md) and [backoffice contracts](docs/BACKOFFICE_API_CONTRACTS.md). Use actual OpenAPI and server responses as authoritative; older documents can describe earlier stages.

## 5. Gameplay and persistence

- **Catalog and deck rules:** Rissa (BASE) enabled, Acciacchi (AILMENTS) disabled. The initial catalog has 65 elders and 15 consumables. A Base deck has 15–20 elders, weight at most 90 + 5n, at most floor(n/2) per faction, configured rarity/copy limits, at most 10 saved decks including the starter and 100-character deck names. Retired cards stay readable but cannot enter new valid decks or new draws. See [Deck, catalog and pack contracts](docs/DECK_CATALOG_PACK_CONTRACTS.md) and the [Italian player rulebook](docs/RULEBOOK.md).
- **Packs:** the original MEMORIES/MEDALS/RELICS prices are 100/400/1000 credits; DRAWER is disabled. Active staff-configured Base packs contain five distinct models drawn without repetition within the configured rarity quotas. Purchase/debit and opening/allocation are transactional.
- **Economy:** zero credits at registration; the first eligible authenticated activity on a new Rome date counts even in an existing session. Consecutive days grant 3 credits once per day; gaps reset the streak to one on the next access, preserving best streak. A win grants 15, a draw 5, a loss 0, within three daily slots against distinct opponents. The first completed match against an opponent consumes a slot even on loss. The dashboard reports recent activity, weeklyAccess, dailyCredits, bestStreak and bounded histories. See [Dashboard](docs/DASHBOARD.md) and [Daily access](docs/DAILY_ACCESS.md).
- **Challenges:** manual and automatic matchmaking produce pending requests, never an immediately started battle. Eligible active sessions seen within two minutes are preferred; otherwise an eligible previously seen account may be selected. A recipient must accept with a valid deck. Requests expire after 72 hours; snapshots protect simulation inputs. Battles begin at 20 house points, use simultaneous rounds and up to 40 turns. The backend exposes only elapsed turns before settlement, then persisted typed replay and results. See [Battle replay](docs/BATTLE_REPLAY.md).
- **Trades:** a direct one-for-one proposal specifies recipient, offered physical copy and requested model. Only the offered copy is initially reserved. The recipient accepts/rejects; the sender cancels; 72-hour expiry releases the offer. Acceptance rechecks both parties and selects a tradable recipient copy atomically. No counteroffer or additional sender confirmation is required. See [Trades](docs/TRADES.md) and [Tradable cards](docs/TRADABLE_CARDS.md).
- **Artwork:** 65 elder and 4 pack originals are versioned in the startup bundle. PostgreSQL BYTEA storage exposes relative binary URLs, ETags and 304 responses. Previously managed artwork is not overwritten by startup imports. Staff uploads allow PNG/JPEG/WebP up to 10 MiB per image; global multipart request maximum 12 MiB. Avatars remain 2 MiB PNG/JPEG, resized to fit 512×512. See [Catalog artwork](docs/CATALOG_IMAGES.md) and [Avatars](docs/AVATARS.md).
- **Notifications and publications:** private persistent inbox for challenge, battle, trade, announcement and maintenance events; read/unread state and deduplication. No individual player deletion. Original 228 FAQs have three-level groups; scheduled announcements respect publication windows. See [Notifications](docs/NOTIFICATIONS.md) and [FAQ/publications](docs/FAQ_PUBLICATIONS.md).
- **Maintenance:** Owner/Admin may schedule a window. During it, selected game writes are blocked with 503 while reads, non-persisting deck validation and authorized rejection/cancellation remain available. Running battles are not interrupted. See [Maintenance and modes](docs/MAINTENANCE_MODES.md).
- **Staff:** OWNER > ADMIN > DEVELOPER > USER. Restricted account operations require Owner/Admin and a strictly lower-ranked target. Generic archive writes are forbidden. Credits and active Base pack gifts use a dedicated hierarchy including authorized self-benefits, reason and audit. Archives, CSV, catalog, publications, tickets and maintenance have explicit checks. Fixed demo accounts are a separate local policy. Account erasure removes private data, anonymizes shared history and preserves surviving participants' completed results.

## 6. Database and deployment boundaries

PostgreSQL is the source of truth for game state, credit ledger, collections, deck composition, challenges, battle results, trades, notifications, artwork and attendance. Hibernate currently creates/updates schema; there is no general migration framework. Back up before any real schema upgrade, test a restored copy and retain a rollback plan. Do not enable legacy pending-trade cancellation without specific authorization and a validated backup; see the transition section in [Trades](docs/TRADES.md).

Local Compose uses demonstration credentials, loopback ports and Mailpit. It is not a production deployment template. With direct requests forwarded headers are ignored for password-recovery limits. The integrated Nginx network explicitly trusts only its configured proxy peer and overwrites X-WW-Client-IP; external proxies require separate review. Use HTTPS, appropriate cookie settings, private secrets and a production database for any future deployment. No Render deployment or production migration is part of this snapshot.

Resend is optional: configure WW_RESET_EMAIL_PROVIDER=resend, a private WW_RESET_EMAIL_API_KEY, a verified WW_RESET_EMAIL_FROM and trusted WW_RESET_FRONTEND_ORIGIN. Real delivery has not been tested or authorized for BE-80; provider selection and payload tests, and local Mailpit API delivery, passed.

## 7. Tests and final evidence

CI runs the versioned suite on disposable PostgreSQL 17 with Java 21/Maven and synthetic staff fixtures. **404 JUnit tests in 51 classes and 8 Python tests passed**, with zero failures, errors or skips, in [Backend CI run 48208447984](https://github.com/gruppo-04-wrinklewars/backend/actions/runs/48208447984) at the exact functional tree. The private StaffBootstrapCredentialsTest is excluded.

For a new isolated PostgreSQL database, set both opt-in flags and the explicitly isolated JDBC settings (replace the example placeholders). Do not point these commands at the game or production database.

~~~powershell
$env:WW_ERASURE_DB_TEST = 'true'
$env:WW_BE32_DB_TEST = 'true'
.\mvnw.cmd -B clean test '-Dtest=*,!StaffBootstrapCredentialsTest' `
  '-Dspring.datasource.url=jdbc:postgresql://localhost:5432/wrinklewars_ci' `
  '-Dspring.datasource.username=postgres' `
  '-Dspring.datasource.password=<temporary-test-password>' `
  '-Dspring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect' `
  '-Dspring.jpa.hibernate.ddl-auto=update' `
  '-Dspring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true' `
  '-Dww.notifications.scan-ms=3600000'
python -B -m unittest discover -s tools -p 'test_prepare_catalog_artwork.py' -v
~~~

Create a synthetic fixture before the JUnit run as described in [TESTING.md](docs/TESTING.md), or use the versioned CI workflow. Check target/surefire-reports for the actual counts. The older V8.3.3 runner's 121-test expectation is historical, not the current criterion.

The versioned test-load-v8.3.0.ps1 script uses unique containers/network, synthetic staff and no host ports. The final local run reported:

| Concurrent workers | Requests | Requests/s | p50 ms | p95 ms | Max ms |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 2 | 36 | 28.35 | 21 | 271 | 274 |
| 5 | 90 | 60.49 | 18 | 372 | 444 |
| 10 | 180 | 104.96 | 24 | 344 | 583 |

306 measured requests plus 18 direct-trade smoke requests: zero request errors and failed workers. Remembered-device restoration, token rotation/revocation and daily-access persistence after restart passed. The isolated populated-schema test restored a dump of synthetic data from 737dad7 and upgraded to f6b2f5b; existing business rows and the source database were preserved. This does not certify every historical or production database. The load test is a short local scenario, not a production capacity estimate.

The tested frontend tree at 62e02ee passed 24 real integration checks including canonical routes and rejection of all seven removed aliases. The parent Compose workflow [48210350551](https://github.com/gruppo-04-wrinklewars/wrinkle-wars/actions/runs/48210350551) passed the integrated proxy, Mailpit, attendance, image and multipart tests. The final package is generated by the integration repository; do not combine this backend with the historical V8.3.3 frontend.

## 8. JavaDoc and reference guides

With Docker running, execute:

~~~powershell
powershell -ExecutionPolicy Bypass -File .\generate-javadoc.ps1
~~~

The generator builds English UTF-8 JavaDoc with Java 21 and Maven Javadoc Plugin 3.11.2. Open **target/javadoc/index.html** in a browser; check the Maven log and search. Generated JavaDoc is intentionally unversioned and is not included in the standard GitHub Package completo archive. Generate it locally if required.

| Reference | Contents |
| --- | --- |
| [Architecture](docs/ARCHITECTURE.md) | Historical architectural notes; current layout above |
| [Rulebook (Italian)](docs/RULEBOOK.md) | Player-facing game rules |
| [API contracts](docs/API_CONTRACTS.md) | DTOs and wire values |
| [Registration](docs/REGISTRATION.md) · [Remember me](docs/REMEMBER_ME.md) · [Password reset](docs/PASSWORD-RESET.md) | Account lifecycle and security |
| [Backoffice](docs/BACKOFFICE_API_CONTRACTS.md) | Staff permissions, dedicated endpoints and archive |
| [Deck/catalog/pack](docs/DECK_CATALOG_PACK_CONTRACTS.md) · [Trades](docs/TRADES.md) · [Battle replay](docs/BATTLE_REPLAY.md) | Gameplay API |
| [Daily access](docs/DAILY_ACCESS.md) · [Dashboard](docs/DASHBOARD.md) · [Notifications](docs/NOTIFICATIONS.md) | Player state |
| [Testing](docs/TESTING.md) · [Tooling](docs/TOOLING.md) · [JavaDoc](docs/JAVADOC.md) | Developer validation |
| [Database reset](docs/DATABASE_RESET.md) | Destructive; only by explicit choice after backup |
| [Historical V8.3.3 validation](docs/COLLAUDO-V8.3.3-BACKEND.md) | Historical evidence, not the final regression |

This README supersedes outdated snapshot statements in older task-specific guides, without rewriting historical reports or altering the application.
