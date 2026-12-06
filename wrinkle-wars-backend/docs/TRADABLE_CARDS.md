# Tradable cards (BE-90)

`GET /api/users/{id}/tradable-cards` requires a valid HTTP session for an active, non-deleted account that has completed any required staff setup. Other targets must also be active, non-deleted and not awaiting staff setup, following the existing player lookup rules. No new role restrictions are introduced.

Own collection example: `[{"cardId":13,"quantity":2,"instanceId":124}]`.
Another player's example: `[{"cardId":13,"quantity":2}]`. Identifiers are illustrative. No physical identifiers, email, balance or deck contents are exposed for other players. An empty list means no currently exchangeable model. Results are ordered by model ID. An invalid or revoked session yields 401; an inactive or setup-required requester yields 403; a missing or ineligible target yields 404.

The endpoint reuses `SocialService.tradable`: for each model, quantity is the minimum of non-trade-locked and non-fighting copies, and the number of non-trade-locked copies remaining after retaining the maximum quantity required by any saved deck (never below zero). Only positive quantities are returned. A single copy can be exchanged when not needed by a saved deck or battle. Pending challenges alone do not introduce new locks. The owner's `instanceId` identifies one eligible copy, not every copy.

Availability is a point-in-time advisory view, not a reservation or a guarantee of later exchange. Direct trade validation remains authoritative; see [TRADES.md](TRADES.md). The representative eligible instance is chosen deterministically by highest physical ID; quantities are unchanged. No database schema change or frontend change is required by BE-90 itself. The ten new HTTP integration tests include real PostgreSQL availability checks and generated OpenAPI verification. See `TESTING.md`.
