# Wrinkle Wars V8.1.0 — Rulebook alignment

Base: the supplied `wrinkle-wars-aggiornata-21-11-26(1).zip`.
Reference: `RULEBOOK.md`, copied verbatim from the supplied updated rulebook.

## Changes

- Daily reward eligibility is based on the first completed match against each of at most three distinct opponents, including defeats. Repeated opponents consume no additional slot. Completion dates use Europe/Rome. The dashboard shows consumed slots, not just positive rewards.
- Pending challenges keep immutable card snapshots without physically reserving cards. Deck changes and deletion do not alter snapshots. Active battles prevent deck edits/deletion and transfers of still-owned participating copies. Snapshot ownership is independent of later trades.
- Trade recipients may withdraw a counteroffer; cancellation releases both reservations. Transfers recheck ownership, saved-deck requirements and active battles. Repeated sequential transfers remain possible.
- Inactive accounts cannot be found for new requests or accept/complete pending requests. Account deletion cancels open requests and preserves already started battles and shared history. Deleted accounts are represented by an inaccessible anonymized identity to satisfy existing foreign keys; historical display name is `Account Eliminato`. Personal data, credentials and private resources are removed or invalidated. Referenced technical card records are retained only for historical integrity.
- Staff have the same game resources, streak and reward rules as players after mandatory setup. A startup upgrade initializes missing staff resources once, avoiding duplicate starter grants.
- Backoffice role hierarchy and password restrictions remain. Rule configuration and operational/history records are read-only through generic CRUD, preventing bypass of game constraints or rewriting shared history. Authorized CRUD on administrative/catalog records remains available. Catalog elder cards must have ATK >= 1 and HP between 1 and 11.
- Base collection and overall catalog completion are shown separately. Acciacchi and Cassetto are marked as coming soon; consumables remain catalog-only. Pack probability explanations distinguish a single rarity draw from a whole pack. The rulebook is downloadable through the frontend. No real-money purchasing.
- The existing independent `BaseGameEngine` and visual assets are preserved.

## Upgrade notes

Back up the PostgreSQL database before replacing the project. Hibernate's existing `ddl-auto=update` is expected to add nullable account upgrade columns (`deleted_at`, `game_initialized`, `bootstrap_identity`). The startup upgrade clears obsolete challenge locks while retaining current active-battle reservations. Existing balances and completed match rewards are not retroactively recalculated. Pending legacy challenges retain their snapshots. A database reset is not required by design, but migration against the user's existing database has not been run in this environment.

## Verification

Run from `wrinkle-wars-backend` on the development PC:

```powershell
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

From `frontend` in a second terminal:

```powershell
npm ci
npm run build
npm run dev
```

Use two or more accounts to test the reward scenarios, pending deck deletion and trade, active battle restrictions, counteroffer withdrawal, deactivation and deletion during battle, historical replay, staff gameplay and concurrent operations. Local checks are not a substitute for these PostgreSQL/browser integration tests.

> Superseded by V8.1.1 for account deletion: the anonymous account-row approach above is no longer used. See CHANGELOG-V8.1.1.md.
