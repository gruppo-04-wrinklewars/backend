# HTTP contracts (BE-84 — group A)

OpenAPI: `/v3/api-docs`, declared contract version **8.4.0**. Swagger UI: `/swagger-ui.html`. This is the API contract version, not a change to the Maven artifact or a deployment. All fixed public and player endpoints use explicit DTOs at the HTTP boundary. Internal game service maps, archived engine logs and audit snapshots are not public schemas; this group does not change calculations or persistence. Existing JSON property names and aliases remain until their dedicated tasks. Administrative DTOs and archive metadata/envelopes are documented in [BACKOFFICE_API_CONTRACTS.md](BACKOFFICE_API_CONTRACTS.md).

| Endpoint | Response | Notes |
| --- | --- | --- |
| GET /api/profile | AuthResponse | Account fields as before; optional names and avatar timestamp |
| GET /api/profile/stats | ProfileStats | matches, wins, uniqueCards, catalogSize; database aggregates over the entire history |
| GET /api/credits | CreditsResponse | credits, rewardedMatchesToday, maxRewardedMatches |
| GET /api/streak | StreakResponse | streak |
| GET /api/dashboard | DashboardResponse | user, streak, bestStreak, dailyCredits, credits, rewardedMatchesToday, maxRewardedMatches, latestBattles, latestTrades (maximum five), weeklyAccess (Monday-to-Sunday observed dates); compatibility fields unopenedPacks, matches, trades. See [DASHBOARD.md](DASHBOARD.md) and [DAILY_ACCESS.md](DAILY_ACCESS.md). |
| GET /api/game-modes | GameModeResponse[] | code, name, enabled; BASE/Rissa true, AILMENTS/Acciacchi false; deck validation/save and direct/automatic challenges reject AILMENTS with 409 |
| POST /api/decks/validate | DeckValidationResponse | valid, weight, maxWeight, count, maxFaction, errors; AILMENTS returns 409; see [DECK_CATALOG_PACK_CONTRACTS.md](DECK_CATALOG_PACK_CONTRACTS.md) |
| GET /api/battles/history, /api/matches | BattleSummary[] | Completed only; page=0, limit=20 (1–100); no seed/historyJson. Detail separate. |
| GET /api/trades | TradeResponse[] | Participant only; all statuses; page=0, limit=20 (1–100). |
| GET /api/matches/{id} | MatchResponse | Participant-only completed detail; typed replay with seed, engineVersion, startedAt, completedAt, turns; legacy historyJson string and numeric turns retained; winnerId nullable, createdAt denotes completion; 404/403/409 |
| GET /api/challenges/{id}/progress | RunningBattleProgress or CompletedBattleProgress | Only elapsed canonical A/B turns and rounds; final outcome, winnerId and reason absent until settlement; see [BATTLE_REPLAY.md](BATTLE_REPLAY.md) |
| GET/PUT /api/privacy/cookies | CookieResponse | necessary, analytics, marketing, recorded |
| GET /api/privacy/consents | ConsentResponse[] | id, necessary, analytics, marketing, action, policyVersion, date |
| POST /api/support/messages | SupportReceipt | ticketId, status, createdAt |
| GET /api/support/messages | SupportItem[] | id, type, subject, message, status, createdAt; owner scoped |
| GET /api/support/messages/{id}/replies | SupportReply[] | id, text, createdAt, authorId; owner scoped |
| GET /api/public/maintenance, PUT /api/backoffice/maintenance | MaintenanceResponse | active, scheduled; startsAt, endsAt, message omitted when no window exists; retained after expiry until cancelled or replaced; PUT restricted to Owner/Admin |
| DELETE /api/backoffice/maintenance | 204 | Owner/Admin, CSRF required; clears the window; repeat cancellation is safe |
| GET /api/public/publications | PublicationResponse[] | id, kind (faq/annuncio), title, content, group, order (one-based position); original FAQs first in numeric seed order, new FAQs by creation and ID, existing announcement visibility/order |
| GET /api/auth/csrf | CsrfResponse | token; no remembered identity restoration |
| POST /api/auth/login | AuthResponse | Optional boolean rememberMe defaults to false; USER only; cookie issued separately from JSON |
| GET /api/auth/me | AuthResponse | Current session or restored remembered device; invalid credentials return 401/403 |
| POST /api/auth/logout | 204 | CSRF required; revokes current device and clears cookie, no identity restoration |
| GET /api/users, GET /api/users/{id} | UserSummary | id, displayName, nullable avatarUpdatedAt; never image bytes |
| GET /api/profile/avatar, GET /api/users/{id}/avatar | PNG/JPEG | Authenticated visible target only; 200/304, 401/403/404; private ETag revalidation |
| POST /api/profile/avatar | AvatarUpdatedResponse | Multipart avatar, PNG/JPEG, 2 MiB, resized to fit 512 pixels; timestamp only |
| DELETE /api/profile/avatar | 204 | CSRF required; timestamp advances on removal |
| POST /api/auth/forgot-password | MessageResponse | 202, generic recovery message |

Profile edits, password change, account deletion, staff activation, challenge creation/automatic/acceptance, deck rename, legacy pack purchase, cookie preferences, support and maintenance use typed request bodies. Missing optional fields retain existing defaults. Cookie analytics/marketing accept literal JSON booleans or omitted/null (false); invalid non-boolean values return 400 rather than treating strings as consent. The always-required necessary cookie preference cannot be disabled. Challenge identifiers preserve integer parsing (including numeric strings), rejecting fractional values. Maintenance accepts only startsAt, endsAt and message and keeps existing date validation and staff permissions. No new fields, account privileges or mutations are introduced.

## Wire values and formats

- Faction: WISE, GRUMBLERS, NOSTALGIC, FORGETFUL. Rarity: PORCELAIN, SILVER, GOLD, DIAMOND. These are also the only map keys in rules rarityLimits and copyLimits; values reflect the configured limits; PORCELAIN total limit is null (unlimited) in the seeded configuration. Type: ELDER, CONSUMABLE. Consumables have null faction, rarity, atk, hp and weight. Seeded category names are Rimedi della nonna, Imprevisti, Cimeli di famiglia (existing database names, not newly invented codes). Pack rarities retains the repeated rarity/category names, and content aggregates the same database quotas. See [DECK_CATALOG_PACK_CONTRACTS.md](DECK_CATALOG_PACK_CONTRACTS.md).
- Mode: BASE, AILMENTS. Challenge response status: PENDING, IN_PROGRESS (virtual), ACCEPTED (completed), DECLINED, CANCELLED, EXPIRED. Progress status: IN_PROGRESS, COMPLETED. Outcome: VITTORIA, PAREGGIO, SCONFITTA. End reason: HOUSE_POINTS_ZERO, DECK_EXHAUSTED, TURN_LIMIT. Winner may be null for a draw or an erased account; outcome remains authoritative. Legacy stored turn/round fields that were absent are not invented.
- Trade status: PENDING, ACCEPTED, DECLINED, CANCELLED, EXPIRED; COUNTER_OFFERED legacy only in TradeResponse. Dashboard latestTrades uses TradeResponse; legacy trades keeps the compact DashboardTrade fields with persisted status. Physical identifiers remain private under BE-90/95. Deleted participant IDs are null; name is Account eliminato; deactivated nicknames are retained.
- Pack model code is a dynamic string, not an enum. MEMORIES, MEDALS, RELICS, DRAWER are seeded examples. Purchase status: UNOPENED, OPENED; inventory is unopened only. Publication kind: faq, annuncio (existing lowercase wire values); publication lifecycle: PROGRAMMATO, PUBBLICATO, SCADUTO. Ticket type: CONTACT, SUPPORT. Ticket status: OPENED, IN_PROGRESS, RESOLVED, CLOSED. Consent action: SALVATO, DECLINED.
- NotificationType enum is authoritative: CHALLENGE_RECEIVED, CHALLENGE_ACCEPTED, CHALLENGE_DECLINED, CHALLENGE_CANCELLED, CHALLENGE_EXPIRED, BATTLE_COMPLETED, TRADE_RECEIVED, TRADE_COUNTER_OFFERED (historical), TRADE_ACCEPTED, TRADE_DECLINED, TRADE_CANCELLED, TRADE_EXPIRED, ANNOUNCEMENT_PUBLISHED, MAINTENANCE_SCHEDULED. Nullable reference IDs are documented; event keys are not exposed.
- Timestamps use ISO-8601 UTC strings (e.g. 2026-12-06T12:00:00Z); local business-day calculations continue to use Europe/Rome. UI translations are a frontend concern. Dates, IDs and machine values must not be interpreted as localized display labels.

Catalog image contracts are specified in [CATALOG_IMAGES.md](CATALOG_IMAGES.md): public binary GET with ETag/304, relative imageUrl or null in model/purchase DTOs, staff multipart PUT and DELETE. An optional reviewed artwork bundle can now be imported at startup; real updated artwork is not yet included.

## Errors and authentication

The HTTP session cookie and session CSRF token remain authoritative for ordinary requests. A valid remembered device can establish a new session on protected endpoints after CSRF validation for unsafe methods; see [REMEMBER_ME.md](REMEMBER_ME.md). JSON problem responses use `application/problem+json`: type, title, status, detail (safe Italian text), optional instance. Neither database exceptions nor stack traces are exposed. 400 invalid input, 401 missing/revoked session, 403 forbidden operation/CSRF, 404 missing resource, 409 game/data state conflict, 429 existing support/recovery limits, 503 scheduled maintenance. Successful no-content actions return 204 with no body. Existing successful 200/201/202 semantics remain. The OpenAPI customizer explicitly documents relevant codes and uses the ApiProblem schema. HTTP 404 for an unmapped resource or missing match is localized. Existing limits, maintenance rules and other authorization checks remain in their services.

## Scope and next work

Group A is a contract refactor and regression check, not a redesign of dashboard statistics, battle history, deck/catalog rules, images, remembering sessions, avatar lookup, FAQ ordering or administrative permissions. BE-89 is documented in [DECK_CATALOG_PACK_CONTRACTS.md](DECK_CATALOG_PACK_CONTRACTS.md). Dedicated tasks are tracked separately; BE-86 avatar contracts are documented in [AVATARS.md](AVATARS.md), and BE-91 group A in [FAQ_PUBLICATIONS.md](FAQ_PUBLICATIONS.md) and group B in [MAINTENANCE_MODES.md](MAINTENANCE_MODES.md). Group B covers backoffice fixed responses, dynamic archive envelopes, administrative metadata and the localized 405/406/415 responses. See [BACKOFFICE_API_CONTRACTS.md](BACKOFFICE_API_CONTRACTS.md). No schema migration, frontend change, rulebook edit or production operation is required. See [TESTING.md](TESTING.md).

## Account validation (BE-96)

Newly assigned passwords are limited to 72 UTF-8 bytes; the existing eight-character minimum and initial staff twelve-character complexity requirement remain unchanged. Registration names are optional and limited to 80 characters each. Email is limited to 254 characters for registration, profile editing and staff activation. Invalid input uses the existing HTTP 400 problem contract. No request fields are added or removed.

## Support submission identity (BE-98B)

`POST /api/support/messages` still requires CSRF and permits anonymous contact. When an authenticated session or a valid remembered player device is available, the ticket belongs to that account and the supplied name/email are ignored. Invalid or revoked passive cookies grant no identity; guests must supply valid contact fields. Stale authenticated sessions are rejected rather than silently downgraded. Cookie rotation and no-store behavior follow the existing Remember me contract. Ticket ownership checks on reads remain unchanged.
