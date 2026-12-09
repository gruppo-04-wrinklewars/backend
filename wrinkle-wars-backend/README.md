# Wrinkle Wars - Backend

Java 21 / Spring Boot 4.1.2 / PostgreSQL 17 backend. See the [integration repository](https://github.com/gruppo-04-wrinklewars/wrinkle-wars#readme) for full installation and deployment instructions. The React frontend is published in the [frontend repository](https://github.com/gruppo-04-wrinklewars/frontend).

## Local backend startup

1. Start Docker Desktop (Linux containers).
2. The tracked `STAFF-CREDENTIALS.txt` contains the original demonstration bootstrap credentials for the authorized local distribution. No manual copy is required. Complete staff activation at first login. The example file remains available for custom local credentials; never commit deployment credentials or the private credential test.
3. Run `docker compose up --build -d`.
4. Check `docker compose ps` and `docker compose logs --tail=100 backend`.
5. Swagger: http://localhost:8080/swagger-ui.html; OpenAPI: http://localhost:8080/v3/api-docs.

This repository's Compose stack starts only the backend and PostgreSQL. It mounts the staff file read-only; passwords are not baked into the image. `docker compose down` preserves data; `down -v` deletes it. Do not use local Compose in production.

## Player registration

`POST /api/auth/register` accepts `email`, `displayName`, optional `name` and `surname`, and `password`. Obtain a CSRF token first; a successful registration creates an authenticated session, 15 distinct elder cards, the Starter del Tramonto deck and three unopened MEMORIES packs. Policy acknowledgement fields and the policy-version endpoint are no longer part of registration. Privacy information, cookie preferences and historical acknowledgement records remain available. Frontend changes are tracked separately.

## Tradable cards (BE-90)

Authenticated active players can consult their own or another eligible player's available cards at `GET /api/users/{id}/tradable-cards`. Only the owner receives `instanceId`; other players receive `cardId` and positive `quantity`. See [TRADABLE_CARDS.md](docs/TRADABLE_CARDS.md). The direct one-for-one proposal flow is documented in [TRADES.md](docs/TRADES.md).

## Player, public and administrative API contracts (BE-84)

The declared OpenAPI contract version is 8.4.0. Fixed player/public responses and stable request bodies use explicit DTOs with the existing JSON keys. See [API_CONTRACTS.md](docs/API_CONTRACTS.md) for wire values, dates, nullable/omitted fields and problem details. See [BACKOFFICE_API_CONTRACTS.md](docs/BACKOFFICE_API_CONTRACTS.md) for typed administrative endpoints, dynamic archive envelopes and metadata. Later gameplay tasks remain separate.

## Deck, card and pack contracts (BE-89)

The rules response uses the configured rarity limits (`null` means unlimited); validation and save agree on BASE/AILMENTS. Card and collection responses distinguish deck eligibility from tradability, and pack responses expose aggregated `content` and the purchased pack's model `packId` without removing legacy keys. See [DECK_CATALOG_PACK_CONTRACTS.md](docs/DECK_CATALOG_PACK_CONTRACTS.md).

## Catalog artwork (BE-85)

Card and pack images use separate PostgreSQL BYTEA tables with one optional image per model. The JSON contract returns relative image URLs or null, never legacy external URLs. Authorized staff upload validated PNG/JPEG/WebP files up to 10 MiB through dedicated multipart endpoints; the avatar limit remains 2 MiB. See [CATALOG_IMAGES.md](docs/CATALOG_IMAGES.md). The optional original-artwork bundle is prepared from an explicitly reviewed frontend Git revision with `tools/prepare_catalog_artwork.py` and imported automatically at startup; previously managed images are never overwritten or restored. See the same guide for the check-only command and the remaining asset acquisition step. The 65 updated elder images have not yet been bundled: the old frontend assets must not be used.

## Dashboard economy and history (BE-88)

The dashboard adds `bestStreak`, `dailyCredits`, `maxRewardedMatches` and `weeklyAccess` while retaining the existing fields. See [DASHBOARD.md](docs/DASHBOARD.md). Recent activity uses `latestBattles` and `latestTrades` (maximum five), and the battle/trade history endpoints use bounded SQL queries. Battle replay remains available only through the match detail.

## Remembered devices (BE-87)

`POST /api/auth/login` accepts optional boolean `rememberMe` (default false). Only players receive a 30-day HttpOnly device cookie; ordinary sessions still expire after 30 minutes of inactivity. Obtain session CSRF before writes. The client can restore identity through `GET /api/auth/me`; logout revokes the current device. See [REMEMBER_ME.md](docs/REMEMBER_ME.md) for security, HTTPS configuration and the restart smoke test.

## Player avatars (BE-86)

Authenticated accounts can read visible player avatars using `GET /api/users/{id}/avatar`, in addition to `GET /api/profile/avatar`. Both reads use private revalidation with ETags. `UserSummary.avatarUpdatedAt` tracks upload and removal; the PNG/JPEG multipart upload limit remains 2 MiB and the stored image fits 512×512 pixels. See [AVATARS.md](docs/AVATARS.md).

## Public FAQ and announcements (BE-91, group A)

`GET /api/public/publications` provides the 228 original FAQ (unless explicitly withdrawn), staff-created FAQ and currently visible announcements. The additive `order` field is a one-based position; `group` retains its three-level category. The selective BE-91 FAQ update preserves staff edits and withdrawals. See [FAQ_PUBLICATIONS.md](docs/FAQ_PUBLICATIONS.md).

## Maintenance and game modes (BE-91, group B)

`GET /api/public/maintenance` and `GET /api/game-modes` are public. Active maintenance blocks selected game mutations, not reads, deck validation or authorized challenge/trade rejection and cancellation. Rissa remains enabled and Acciacchi disabled. See [MAINTENANCE_MODES.md](docs/MAINTENANCE_MODES.md).

## Battle progress and replay (BE-93, group A)

`GET /api/challenges/{id}/progress` exposes only elapsed turns and completion-gated results. `GET /api/matches/{id}` adds the typed `replay` object without removing the legacy `historyJson` string or numeric `turns`. See [BATTLE_REPLAY.md](docs/BATTLE_REPLAY.md).

## Backoffice safeguards (BE-93, group B)

Staff setup and role checks, read-only generic archives, dedicated mutations, ticket validation and CSV/audit boundaries are covered by HTTP regression tests. Ticket reply/status payloads now reject non-string values and unknown keys. See [BACKOFFICE_API_CONTRACTS.md](docs/BACKOFFICE_API_CONTRACTS.md#be-93-group-b-safeguards).

## Local password recovery (Mailpit)

The backend-only Compose stack captures recovery emails in Mailpit at http://localhost:8025 by default, without credentials or external delivery. The branded Italian HTML template and plain-text alternative are rendered with the account nickname and single-use link. See [PASSWORD-RESET.md](docs/PASSWORD-RESET.md) for the HTTP flow and optional Resend configuration. Keep the inbox private and use synthetic accounts only. The frontend must implement the documented reset-link flow separately.

## Canonical API routes (BE-92)

Use the canonical pack, collection, deck, history and rejection routes. See [LEGACY_ENDPOINT_MIGRATION.md](docs/LEGACY_ENDPOINT_MIGRATION.md) for the seven removed aliases and frontend handoff. Match detail remains at GET /api/matches/{id}.

## JUnit regression

Use Java 21/Maven or the Maven 3.9 image with Java 21. Follow [TESTING.md](docs/TESTING.md) to use synthetic staff fixtures, a new disposable PostgreSQL 17 database and both opt-in flags (`WW_ERASURE_DB_TEST=true`, `WW_BE32_DB_TEST=true`). Override the test datasource and dialect with JVM properties. The current versioned suite contains 404 tests. Check `target/surefire-reports` for zero skips, errors and failures. The original `StaffBootstrapCredentialsTest` is private and is run locally only from an authorized distribution; it is excluded from shared CI. Never use the game database for tests.

## JavaDoc

With Docker Desktop running, execute `powershell -ExecutionPolicy Bypass -File .\generate-javadoc.ps1` from this directory. The script uses Maven and Java 21 to produce English UTF-8 HTML, checks the index, representative class links and search assets, and records the Maven log. Open `target/javadoc/index.html` after successful generation. Generated output stays local and is not committed; include it in the final authorized ZIP if required. See [JAVADOC.md](docs/JAVADOC.md).

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Rulebook (Italian player-facing content)](docs/RULEBOOK.md)
- [Historical V8.2.0 changelog](docs/CHANGELOG-V8.2.0.md)
- [Historical V8.3.3 backend validation](docs/COLLAUDO-V8.3.3-BACKEND.md)
- [Local configuration](docs/CONFIGURAZIONE-LOCALE.md)
- [Database reset](docs/DATABASE_RESET.md) - destructive; only by explicit choice after backup.
- [Testing and regression](docs/TESTING.md)
- [Development tooling and CI](docs/TOOLING.md)
- [Password recovery](docs/PASSWORD-RESET.md)
- [Persistent notifications](docs/NOTIFICATIONS.md)

Historical documents also describe the previous monorepo with a nested frontend. Follow this guide and the integration repository README for current paths. BE-81 adds two nullable user columns for password recovery; BE-83 adds the notifications table. Test the schema upgrade on an isolated copy before deployment. The final frontend and load regression remain deferred to BE-80.

## Account input validation (BE-96)

Email is limited to 254 characters, optional registration names to 80 each, and newly assigned passwords to 72 UTF-8 bytes. See [Registration](docs/REGISTRATION.md).

## Support identity (BE-98B)

Support submissions resolve a valid remembered player device before saving the ticket. Guests retain anonymous contact; authenticated sessions use the account identity. Invalid passive cookies do not authenticate, and revoked authenticated sessions are rejected.

## Password recovery behind a trusted proxy (BE-98A)

Direct requests ignore forwarded IP headers. The optional `WW_RESET_TRUSTED_PROXY` setting accepts one numeric IP address; see [Password reset](docs/PASSWORD-RESET.md) for the required network isolation and header overwrite contract. The integration repository must explicitly configure its proxy; no external deployment is configured by this change.

## Daily access calendar (BE-99)

The first eligible authenticated activity on a new Europe/Rome date records attendance and applies the existing streak reward once. The dashboard exposes the seven observed dates of the current week. No historic dates are fabricated and no background accrual is introduced. See [DAILY_ACCESS.md](docs/DAILY_ACCESS.md).
