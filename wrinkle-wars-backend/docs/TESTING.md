# Test strategy and regression (BE-77)

## Scope and evidence

This guide describes backend main at `739a2e45f25e48a88fa185a2e1abb6ada166aac7` (BE-83) and its documentation-only BE-77 update. No application behavior, fixture data or test assertions are changed by BE-77. Test identifiers and diagnostic text use English; player-facing Italian strings in fixtures and assertions are intentionally preserved.

The BE-83 local run and [successful GitHub Actions run 47528307322](https://github.com/gruppo-04-wrinklewars/backend/actions/runs/47528307322) established a baseline of 144 versioned JUnit tests, with zero failures, errors or skips. This is historical evidence, not a claim that the BE-77 candidate has already passed. Record the actual BE-77 results from its local validation and CI separately.

## Backend test inventory

| Test class | Test methods | Coverage |
| --- | ---: | --- |
| `AccountErasurePostgresTest` | 3 | Checks hard account erasure, removal of personal references and preservation of surviving match history on disposable PostgreSQL. |
| `BackofficeManagementPostgresTest` | 15 | Exercises role-scoped account, credit, pack, card and publication operations against PostgreSQL. Each test rolls back its changes. |
| `BackofficePrivacyTest` | 3 | Checks backoffice access for ordinary players and authorized staff roles. |
| `BackofficeV830HttpPostgresTest` | 13 | Exercises authenticated HTTP requests, CSRF, filters, exports, maintenance, publication windows and dashboard statistics on PostgreSQL. |
| `BaseGameEngineTest` | 3 | Checks deterministic combat, simultaneous defeat handling and deck-exhaustion outcomes without a database. |
| `Be16To32PostgresTest` | 8 | Exercises registration, deck ownership, pack opening, purchases, rewards and social flows on isolated PostgreSQL, including concurrent requests. |
| `ChallengeResponseHttpPostgresTest` | 1 | Checks creation and acceptance timestamps in challenge list and detail responses without changing the persisted challenge status. |
| `ChallengeResponseTimestampTest` | 4 | Checks timestamp mapping for pending, running, completed and declined challenges, including name enrichment. |
| `ErasedMatchHistoryTest` | 3 | Checks surviving match results and daily reward slots after an opponent account is erased. |
| `MatchmakingPresenceTest` | 4 | Checks online presence across authenticated sessions, logout and credential changes. |
| `MatchmakingServiceTest` | 6 | Checks eligible opponent selection, online priority, recent activity and stable tie-breaking. |
| `NotificationPostgresTest` | 13 | Exercises persistent inbox authorization, read state, event delivery, deduplication, account erasure and rollback on isolated PostgreSQL. |
| `PasswordResetDispatcherTest` | 2 | Checks independent request and reset-attempt limits without contacting an email provider. |
| `PasswordResetPostgresTest` | 9 | Exercises recovery tokens, mocked delivery, account eligibility, CSRF, session revocation and concurrent token consumption on PostgreSQL. |
| `RegistrationResourcesTest` | 2 | Checks registration ownership using the persisted user returned by merge, and null initial optimistic-lock versions. |
| `RegistrationHttpPostgresTest` | 6 | Verifies registration HTTP/session/CSRF, starter and legacy acknowledgement integrity, generated OpenAPI and selective FAQ upgrades. |
| `RewardSlotPolicyTest` | 4 | Checks daily reward slots based on distinct opponents rather than repeated matches or results. |
| `ShopConcurrencyPostgresTest` | 5 | Exercises real concurrent purchases, pack opening, daily logins and staff benefits using independent PostgreSQL transactions. |
| `SocialChallengeServiceTest` | 3 | Checks authorization and idempotence when rejecting a challenge without transferring or retaining unnecessary reservations. |
| `SocialTradeServiceTest` | 13 | Checks complete proposals, recipient-only acceptance, ownership transfer, rejection/cancellation authority, expiry, unavailability and legacy safety. |
| `StaffOnboardingTest` | 4 | Checks initial staff activation, role restrictions and revocation of sessions after password changes using synthetic fixtures. |
| `WrinkleWarsBackendApplicationTests` | 2 | Checks application context startup and database connectivity using the configured test data source. |
| `JacksonConfigurationTest` | 1 | Checks JSON serialization and deserialization with the configured message converter. |
| `AuditTrailServiceTest` | 1 | Checks audit before/after changes and exclusion of password fields. |
| `BackofficeManagementTest` | 9 | Checks staff hierarchy, self-benefit rules, input validation and rejection of generic writes before persistence. |
| `BackofficeRolePermissionTest` | 5 | Checks role hierarchy and linked-record scope, including rejection of password edits. |
| `BackofficeSafetyTest` | 3 | Checks protected fields, page bounds and safe CSV escaping. |
| `BackofficeV830RulesTest` | 5 | Checks maintenance and publication window boundaries, write restrictions and CSV formula protection. |
| `TradableCardsHttpPostgresTest` | 10 | Checks authorized public/own availability, account eligibility, privacy, saved decks, trade locks, pending and active challenges, and OpenAPI. |
| `DirectTradeHttpPostgresTest` | 14 | Verifies direct trade HTTP, authorization, privacy, reservations, availability, expiry, legacy upgrade, FAQ and OpenAPI. |
| `DirectTradeConcurrencyPostgresTest` | 2 | Competing committed PostgreSQL transactions cannot accept one trade twice or take the same requested copy. |
| `PlayerApiContractsHttpPostgresTest` | 12 | Checks fixed player/public wire shapes, enum codes, timestamps, strict cookie consent, authorization, problem details, maintenance and OpenAPI. |
| `BackofficeApiContractsHttpPostgresTest` | 15 | Checks typed backoffice requests/responses, metadata, scope, hierarchy, audit, catalog, packs, publication, tickets, localized protocol errors and OpenAPI. |
| `DeckCatalogPackHttpPostgresTest` | 14 | Verifies rules, deck IDs and limits, mode consistency, retired/owned catalog, availability, pack quotas and purchase IDs, inventory, ownership and OpenAPI. |
| `CatalogImageHttpPostgresTest` | 14 | Verifies separate BYTEA storage, conditional image GET, upload limits, real WebP decoding, authorization, audit, scalar catalog queries, FK cascade and OpenAPI. |
| `CatalogImageSeedPostgresTest` | 12 | Exercises the complete synthetic 65 elder + 4 pack seed, idempotency across transactions, staff changes, existing images and historical audit protection, invalid manifests/files and atomic rollback. |
| `DashboardEconomyPostgresTest` | 7 | Record persistence and backfill, streak reset, daily credit filters and Rome DST boundaries, additive dashboard contract. |
| `DashboardHistoryPostgresTest` | 12 | Bounded history, deterministic ordering, authorization, privacy, profile aggregates, daily slots, dashboard trade DTO and OpenAPI. |
| `RememberMePersistencePostgresTest` | 12 | Committed device credentials, rotation grace, expiry, revocations, account erasure, archive privacy and concurrent daily rewards. |
| `RememberMeHttpPostgresTest` | 26 | Opt-in/out, cookie flags, session restore, CSRF, logout, revocation, concurrency, presence, OpenAPI and optional support identity/ownership. |
| `AvatarHttpPostgresTest` | 15 | Authenticated own/other avatars, cache validators, visibility, image limits, metadata, CSRF, remembered restoration and OpenAPI. |
| `PublicContentHttpPostgresTest` | 10 | Original FAQ seed and selective upgrade, staff edits/withdrawals, hierarchy/order, public and staff HTTP, announcement windows and OpenAPI. |
| `MaintenanceModesHttpPostgresTest` | 12 | Maintenance public states, role/CSRF validation, blocked mutations and allowed reads/cancellation, disabled mode and OpenAPI. |
| `BattleReplayHttpPostgresTest` | 10 | Participant-only status and progress, elapsed canonical turns, typed replay, legacy compatibility, erased winner, engine log and OpenAPI. |
| `BackofficeSafetyHttpPostgresTest` | 10 | Staff setup, session revocation, generic write denial, role hierarchy, self-benefit, ticket payloads, CSV scope, audit and OpenAPI. |
| `PasswordResetMailerTest` | 7 | Provider selection, origin restrictions, HTTP payload, HTML/text parity and safe nickname rendering. |
| `AccountValidationHttpPostgresTest` | 14 | Account field bounds, BCrypt UTF-8 limits, starter allocation and password assignment across HTTP flows. |
| `RecoveryClientAddressTest` | 10 | Exact proxy trust, numeric IP normalization, invalid and duplicate headers, direct requests and both controller call sites. |
| `DailyAccessHttpPostgresTest` | 10 | Committed attendance, ordinary and remembered sessions, concurrency, missing days, private calendar, date boundaries, cascade and OpenAPI. |
| `DemoStaffPolicyTest` | 2 | Fixed demonstration staff policy. |
| `LegacyEndpointRemovalHttpPostgresTest` | 4 | Removed HTTP routes, canonical reads and purchase, no alias side effects, match detail and OpenAPI. |
| **Total** | **404** | **51 versioned test classes** |

The separate Python staging-tool suite runs eight synthetic Git tests without contacting GitHub or a database: `python -B -m unittest discover -s tools -p 'test_prepare_catalog_artwork.py' -v` from the backend directory. CI runs both suites. The test profile disables automatic import of optional real artwork; the JUnit seed suite calls the importer explicitly with generated raster files. Actual original-artwork decoding and startup verification must be performed on an isolated database when the reviewed asset bundle is available.

## Isolation and execution

- Use Java 21, Maven 3.9 and a fresh PostgreSQL 17 database. The regular CI job is `.github/workflows/backend-tests.yml`; it uses a disposable PostgreSQL service, creates a synthetic staff fixture and verifies all 404 tests ran with zero errors, failures and skips. Never point these commands at Render or any real database.
- `WW_ERASURE_DB_TEST=true` enables erasure and shop concurrency suites; `WW_BE32_DB_TEST=true` enables the other opt-in PostgreSQL suites. The test profile defaults to an in-memory H2 database for application context testing, but the CI invocation explicitly overrides it with isolated PostgreSQL. Do not equate the default H2 smoke check with the full PostgreSQL regression.
- For the CI-equivalent invocation, set both flags, the isolated JDBC URL, username and temporary password, `spring.jpa.hibernate.ddl-auto=update`, `spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true`, `spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect` and `ww.notifications.scan-ms=3600000`. The longer scan interval prevents background notification processing from interfering with explicit test scenarios. Run `mvn -B clean test '-Dtest=*,!StaffBootstrapCredentialsTest'` with those settings. Reports: `target/surefire-reports/TEST-*.xml`.
- Transactional integration tests roll back changes where declared. Other integration cases exercise real independent transactions, use synthetic unique accounts, and clean up where required. The disposable database is destroyed after the entire run. Never assume a test rollback makes a production run safe.
- `StaffBootstrapCredentialsTest.java` remains private and excluded from Git and the CI suite. The original demonstration `STAFF-CREDENTIALS.txt` is tracked for local delivery after BE-79; use synthetic OWNER, ADMIN and DEVELOPER accounts in an isolated checkout for shared tests, restoring the tracked demo file afterward. Deployment credentials and private assertions must not be committed.

## Concurrency and integrity

`ShopConcurrencyPostgresTest` covers simultaneous purchases with limited credits, opening the same pack, daily login rewards, and staff self-credit and pack gifts. `Be16To32PostgresTest` covers concurrent purchases/opening and ownership constraints. `PasswordResetPostgresTest` verifies that two concurrent reset attempts cannot consume the same token twice, with email delivery mocked. `NotificationPostgresTest` checks rollback and duplicate delivery across independent transactions, and concurrent marking as read. These tests complement the deterministic game engine and service-level tests; they are not throughput benchmarks.

## Frontend regression: distinguish the two snapshots

The active frontend is a separate repository. Its inspected main revision `d169fcda6ba6757f9f10faf5500c8c4466bf6449` has `dev`, `build`, `lint` and `preview` scripts, but no versioned automated test suite or `test` script was found. The integration repository currently pins `5199654b6e5c25b6a225757a18e6402dc06b5fb6`, which also has no test script. For BE-80, validate the final frontend revision using its declared Node version, `npm ci` and `npm run build`; do not report the build as a count of passed unit tests. No changes to either frontend revision are part of this backend commit. UI/API integration and the parent repository Compose smoke test remain separate checks.

The earlier V8.3.3 English documentation archive contains a different frontend layout (`wrinkle-wars-backend/frontend`) and four Node test modules: `admin-overview.test.mjs`, `backoffice-v830.test.mjs`, `knowledge.test.mjs` and `row-menu.test.mjs`. They cover dashboard presentation, date editing and HTTP wrappers, FAQ/glossary data, and menu placement. Run `node --test tests/*.test.mjs` from that historical frontend directory. A BE-77 preparation run against the archive using Node 22 passed **17/17**, with zero failures or skips. These tests do not certify the current GitHub frontend. Keep the historical archive and current checkout separate; do not copy old frontend source into the active repository.

## HTTP load test

`src/test/load/load-v830.mjs` is invoked by `test-load-v8.3.0.ps1` from the backend directory with Docker Desktop running. The PowerShell harness builds the backend, creates a fresh PostgreSQL 17 service on an isolated Docker network, mounts a synthetic staff fixture, runs Node 22 and saves sanitized backend diagnostics before cleaning up. It publishes no host ports and does not access the live database.

The Node harness waits for the full initial seed (228 FAQs, 80 cards, three enabled Base packs and inactive maintenance), with a 300-second readiness deadline. Readiness probes are excluded from measured requests. Three stages run 2, 5 and 10 concurrent workers. Each worker uses a unique synthetic account, separate session cookie jar and CSRF token, registers, opens one starter pack, repeatedly reads catalog/packs/collection/maintenance and logs out. There are 18 measured requests per successful worker, for 306 in total (the removed policy-version request is no longer counted). Mutations are never retried. The JSON stage output reports request count, errors, failed workers, elapsed seconds, requests/second, p50, p95 and maximum latency. A failed worker, request error or unexpected total fails the run. Success means this scenario passed, not that 306 simultaneous users or production-scale load were proven. Do not use the script against a shared or production database. BE-95 also executes a separate 18-request two-session direct trade HTTP smoke flow, verifying the complete payload, privacy and recipient acceptance; success requires 306/306 benchmark requests plus 18/18 smoke requests (324 total). BE-87 adds a separate synthetic real-container restart smoke, keeping the disposable database alive: ordinary session loss, remembered-device restoration/rotation and logout revocation must all pass. It is not counted in the 324 measured requests.

## BE-77 validation checklist

1. Verify the patch applies only to versioned test sources, the load harness and this guide. Keep assertions, fixtures, test counts and production sources unchanged.
2. Run the full PostgreSQL JUnit regression; require 144/144 with zero failures, errors and skips.
3. Create one local BE-77 commit only after successful backend checks. Push separately, then require GitHub Actions before merging. Record the actual backend results in the issue.

## BE-80 final validation (after frontend completion)

- Freeze and record the final backend and frontend revisions. Run the complete versioned JUnit suite against isolated PostgreSQL.
- Run the final frontend automated suite where available, build the final frontend, and verify integrated UI/API flows. Report actual test counts and any missing automated coverage. The historical 17-test result is not evidence for the final frontend.
- Run the isolated HTTP load scenario against the final backend and record the actual request count, errors, failed workers and timing metrics. Do not reuse historical timings as new results.
- Verify OpenAPI, integrated Docker Compose, schema upgrade on an isolated database copy, email configuration and delivery, and the final ZIP. Frontend and load execution are explicitly deferred from BE-77 to BE-80; no final result is claimed here.
