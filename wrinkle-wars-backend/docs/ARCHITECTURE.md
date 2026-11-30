# Architecture and layering

Inspired by the separation of concerns used in the supplied Caciotta Java project. Game business logic belongs in services, and the deterministic simulation belongs in `game`.

```text
com/wrinklewars/
  config/         Spring Boot, session security, demo seed and startup
  controllers/    HTTP endpoints and request/response mapping
  dto/            Explicit API request/response types
  entities/       JPA fields, relationships, constraints and persistence accessors
  repositories/   Spring Data JPA interfaces, query methods and locks
  services/       Transactions, policies, account, catalog, packs, trades, battles
  security/       Session identity and backoffice authorization
  game/           Pure deterministic BaseGameEngine (no Spring/JPA)
```

**Entity methods:** default constructors plus getters/setters are legitimate and required for JPA. Database orchestration, validations across multiple rows, transfers and reward calculations must remain outside the entities.

## API and database naming

Technical identifiers are English. Java camelCase maps to SQL snake_case through Hibernate's naming strategy. The project uses **37** JPA tables:

- `accepted_trade_cards`
- `active_battles`
- `backoffice_audit_logs`
- `card_instances`
- `card_packs`
- `card_transfer_history`
- `card_types`
- `cards`
- `challenge_card_snapshots`
- `challenges`
- `consent_history`
- `consumable_cards`
- `consumable_categories`
- `consumable_pack_contents`
- `cookie_preferences`
- `credit_transactions`
- `deck_compositions`
- `decks`
- `elder_cards`
- `elder_pack_contents`
- `faction_advantages`
- `factions`
- `game_modes`
- `note_types`
- `offered_trade_cards`
- `pack_purchase_cards`
- `pack_purchases`
- `privacy_acceptances`
- `rarities`
- `requested_trade_cards`
- `roles`
- `static_pages`
- `support_messages`
- `ticket_replies`
- `trades`
- `transaction_types`
- `users`

The 80 original entries in `cards.csv` are kept unchanged. Their Italian content is player-facing; seed import maps Italian faction and rarity names to English database codes.

## Concurrency and authorization

`@Version` on shared entities guards against stale writes. Trade settlement happens inside a transaction, with per-record locking where the service requires it. Authorization checks run in the backend, not only in React. Do not modify repository locks or transaction boundaries casually.
