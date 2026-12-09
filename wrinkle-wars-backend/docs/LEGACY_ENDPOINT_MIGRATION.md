# Canonical endpoint migration (BE-92)

The following seven legacy HTTP routes are removed by this change. Use the existing canonical routes; valid authentication, CSRF, response bodies, validation, transaction rules and game state semantics are unchanged.

| Retired route | Canonical route |
| --- | --- |
| POST /api/shop/purchase | POST /api/packs/{id}/buy |
| GET /api/shop/packs | GET /api/packs |
| GET /api/shop/collection | GET /api/collection |
| GET /api/my-decks | GET /api/decks |
| GET /api/matches | GET /api/battles/history |
| POST /api/trades/{id}/decline | POST /api/trades/{id}/reject |
| POST /api/challenges/{id}/decline | POST /api/challenges/{id}/reject |

For purchases, resolve the numeric pack **model ID** from `GET /api/packs` rather than sending the old technical code in a body. POST the canonical buy URL with a valid session and CSRF token; no request body is required. Opening still uses a separate purchased-instance ID at `POST /api/inventory/packs/{id}/open`. Keep `GET /api/matches/{id}` for completed participant-only replay, and `GET /api/challenges/{id}/progress` for elapsed turns. History pagination remains zero-based with `limit` 1–100. Decline actions are replaced by reject actions; cancel and accept are unchanged. The resulting status `DECLINED` is unchanged. No response aliases (including dashboard compatibility keys or `historyJson`) are removed. BE-95 and BE-94 already handle their separate retired contracts.

## Frontend handoff and release gate

Issue #154 contains the migration table. Update all callers, including dynamically constructed routes, and use model IDs for purchases. This change does not edit frontend files or deploy anything. Static absence of legacy strings in versioned frontend sources is not proof of working browser integration. Verify compatibility of the frontend actually intended for use before merging/releasing the removal. If a caller still needs an alias, migrate that caller first; do not merge the candidate merely because backend CI is green.

## Verification

`LegacyEndpointRemovalHttpPostgresTest` checks missing routes with authenticated sessions and CSRF, absence from generated OpenAPI, no purchase side effect from the retired URL, canonical purchases and reads, and retained match detail. The existing maintenance test checks actual pending challenge and trade rejection via canonical routes after retired URLs return 404. Deck/catalog and history regression coverage is retained. Historical changelogs are not rewritten. Tests use disposable PostgreSQL and synthetic accounts only.
