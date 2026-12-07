# Deck, card and pack contracts (BE-89)

OpenAPI: `/v3/api-docs`, Swagger UI: `/swagger-ui.html`. The declared version remains 8.4.0; this is a backward-compatible extension except for the correction of the porcelain limit, the disabled-mode validation response and rejection of malformed model IDs. The engine, database schema, seed quantities, pricing, reward settlement and existing transactions are unchanged. Existing aliases remain until BE-92.

## Decks and rules

`GET /api/decks`, `GET /api/decks/{id}` and the legacy `/api/my-decks` return `DeckSummary` with a numeric int64 `id` (deck ID), `name`, `mode`, and `cardIds` (global catalog model IDs, repeated once per copy, not owned instance IDs; order is not significant). `POST /api/decks` creates a deck (201), PUT updates, PATCH renames, DELETE returns 204 with no body. Names must be nonblank and at most 100 characters; a player can have up to 10 decks including the starter. Existing authorization, uniqueness and battle-edit restrictions still apply.

`POST /api/decks/validate` accepts the same composition and mode as create/update, but ignores the name and does not persist anything. Missing or null mode means BASE (Rissa); AILMENTS (Acciacchi) returns 409 with `Acciacchi in arrivo` for validation and save. Valid model IDs are positive integers representable by the catalog int32 ID; integer strings previously accepted remain accepted. Fractional or overflowing int64 input returns 400 instead of silently narrowing it. Null, nonpositive and out-of-int32 IDs make validation invalid and do not contribute to weight. A normal invalid composition returns 200 with `valid:false`, `count`, `weight`, `maxWeight`, `maxFaction`, and Italian `errors`; save rejects an invalid composition with 400.

`GET /api/rules` retains the established keys and exposes `maxDecks`, `maxDeckNameLength`, `maxRewardedMatches`. The rarity maps read the persisted rarity configuration used by validation, rather than inventing a second limit. The seeded configuration is:

| Rarity | Total in deck | Copies per model |
| --- | ---: | ---: |
| PORCELAIN | unlimited (`null`) | 4 |
| SILVER | 8 | 3 |
| GOLD | 4 | 2 |
| DIAMOND | 2 | 1 |

A BASE deck has 15–20 elders, maximum weight `90 + 5 * n`, and at most `floor(n/2)` cards of each faction. The existing engine starts with 20 house points and allows up to 40 turns. The reward policy still uses three daily slots against distinct opponents (Europe/Rome); repeated matches against the same opponent do not consume additional slots. The `null` total limit is not a zero limit and does not waive the deck-size or per-model limits. No seed update is made on existing databases; the API reflects the actual persisted configuration.

## Card catalog and personal collection

- `GET /api/cards` retains all catalog models, including retired ones, for existing collections and historical displays. `GET /api/cards?activeOnly=true` excludes inactive models (including inactive consumables). `GET /api/cards/{id}` resolves a known model even when retired; unknown IDs return 404.
- `CardData.availableForDeck` is a boolean model-level flag: true for an active elder, false for retired elders and all consumables. It does not imply ownership. Existing `active` remains unchanged. Consumables retain null `faction`, `rarity`, `atk`, `hp`, `weight`, with category and effect present.
- `GET /api/collection` (and `/api/shop/collection`) is authenticated and retains `cardId` and `quantity` (all owned copies). The additive integer `availableQuantityForDeck` counts copies of active elders excluding `LOCKED_TRADE`, consistent with the existing deck composition validator. It is zero for retired/consumable cards. A saved deck does not consume copies for another saved deck. The existing validator includes copies in active battles for composition checks; separate battle-edit and reservation rules govern when decks can actually be modified or played. This is not a guarantee of deck validity, battle readiness or tradability. Do not substitute it for BE-90/95 `tradable-cards`, which uses additional constraints. No physical identifiers or other users' collection information are exposed.

## Pack model, purchases and inventory

`GET /api/packs` and `/api/shop/packs` still list active pack models. `PackData.id` is the catalog pack model ID; `code` is a dynamic staff-defined technical string. The existing `rarities` repeated-name list is preserved for compatibility. The additive `content` array aggregates database quotas by existing rarity/category name, e.g. `[{"kind":"PORCELAIN","count":4},{"kind":"SILVER","count":1}]`. It is not a second source of extraction rules. The same quota list still drives drawing five distinct elder models without replacement within a pack. Staff-created packs use their actual database compositions.

| Seeded code | Price | Content | Enabled |
| --- | ---: | --- | --- |
| MEMORIES | 100 | 4 PORCELAIN + 1 SILVER | true |
| MEDALS | 400 | 2 PORCELAIN + 2 SILVER + 1 GOLD | true |
| RELICS | 1000 | 2 SILVER + 2 GOLD + 1 DIAMOND | true |
| DRAWER | 100 | 1 Rimedi della nonna + 1 Imprevisti + 1 Cimeli di famiglia | false |

`POST /api/packs/{id}/buy` uses a model ID; the legacy `/api/shop/purchase` uses the model code. `PurchaseResult.id` remains the purchased-instance ID (int64); `packId` is the associated pack model ID (int32). They belong to different ID namespaces and may coincidentally have the same number. `GET /api/inventory/packs` returns only the caller's UNOPENED purchases, including the three free initial MEMORIES packs. Opening uses `POST /api/inventory/packs/{id}/open` with the purchase ID, not the model ID; it returns five `CardData` models and removes the opened purchase from this inventory. Existing ownership, insufficient-credit, disabled-mode, already-opened, transaction and lock behavior are unchanged. Retired models remain readable; the existing rules for opening previously obtained packs remain unchanged.

For current card/pack image URLs, binary retrieval and staff uploads see [CATALOG_IMAGES.md](CATALOG_IMAGES.md). Image fields are relative URLs or null, independent of model and purchase identity.

## Regression and scope

Run `DeckCatalogPackHttpPostgresTest` and the complete isolated PostgreSQL suite, including `ShopConcurrencyPostgresTest` and `Be16To32PostgresTest` for competing purchases/openings, `RewardSlotPolicyTest`, and BE-90/95 trade regressions. See [TESTING.md](TESTING.md). No database migration, production data correction, frontend change, rulebook change or marketing change is part of this task. BE-85 images and BE-92 alias removal remain separate. Verify frontend integration later, especially nullable rarity limits and new fields.
