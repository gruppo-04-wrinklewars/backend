# Maintenance and game modes (BE-91, group B)

The existing maintenance interceptor, persistence, staff authorization and game-mode rules are retained. This group adds explicit API documentation and HTTP regression coverage; there is no schema change and no change to battle mechanics.

## Maintenance status

`GET /api/public/maintenance` requires no login. `MaintenanceResponse` has `active`, `scheduled` and optional `startsAt`, `endsAt`, `message`. Existing behavior is preserved:

| State | active | scheduled | Metadata |
| --- | --- | --- | --- |
| No window | false | false | Omitted |
| Future window | false | true | Present |
| Current window | true | false | Present |
| Expired window | false | false | Present until replaced or cancelled |

Machine times are ISO-8601 UTC. The start is inclusive and the end exclusive. `PUT /api/backoffice/maintenance` schedules or replaces the singleton window; an omitted or blank start defaults to the current time. End must follow both start and current time. A nonblank message of at most 500 characters (after stripping) is required. Invalid fields and timestamps return 400. `DELETE /api/backoffice/maintenance` clears the window and returns 204 without a body, including when no window exists. Both writes require Owner/Admin and CSRF; the existing audit and notification behavior is unchanged.

## Operations during active maintenance

The existing guard returns HTTP 503 with `application/problem+json` and the configured message in `detail` for deck create/update/rename/delete, canonical and legacy pack purchase, pack opening, direct/automatic challenge creation and acceptance, and trade creation/acceptance. Read requests remain available subject to normal permissions. Deck validation is also available. Participant-authorized challenge and trade rejection/cancellation (including existing decline aliases) remain available; their usual authorization and state checks still apply. Login and administrative operations retain their existing policy. A scheduled or expired window does not block writes. Maintenance does not change mode flags or battle states.

## Modes

`GET /api/game-modes` is public and returns `{code,name,enabled}` for `BASE`/`Rissa` (true) and `AILMENTS`/`Acciacchi` (false). Deck validation, creation and replacement, and direct/automatic challenge creation reject `AILMENTS` with HTTP 409 and detail `Acciacchi in arrivo` when maintenance is not independently blocking the operation. The existing disabled Drawer pack behavior is unchanged. No database enum or game engine changes are made.

## Verification

`MaintenanceModesHttpPostgresTest` adds 12 tests on disposable PostgreSQL for state and timestamp shapes, active/future/expired windows, administrative roles/CSRF, invalid input, blocked game writes, allowed reads/validation/rejection/cancellation, modes and generated OpenAPI. Existing `BackofficeV830RulesTest` checks the exact inclusive/exclusive boundaries deterministically. Existing backoffice, deck, direct-trade and other regressions remain enabled. No production service or database is contacted.
