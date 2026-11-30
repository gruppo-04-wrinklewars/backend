# Wrinkle Wars V8.0.2 — Security, audit and battle replay

This release updates the V8.0.1 codebase and does not require a database reset.
All technical file, package, and database names remain in English; end-user text remains in Italian.

## Backoffice permissions

- Staff cannot create or reset any user's password via backoffice HTTP endpoints.
- User registration and self-service profile password changes remain available through normal account flows.
- The users table is editable subject to role hierarchy, but new users must register normally.
- OWNER can modify OWNER, ADMIN, DEVELOPER, and ordinary accounts.
- ADMIN cannot modify OWNER accounts; ADMIN may modify ADMIN, DEVELOPER, and ordinary accounts.
- DEVELOPER cannot modify OWNER or ADMIN accounts; DEVELOPER may modify DEVELOPER and ordinary accounts.
- A staff member cannot assign a role above their own level.
- The same restrictions apply to account deletion and to directly or indirectly owned records
  (e.g. decks, deck composition, card copies, purchases, trades, challenge snapshots,
  ticket replies), and to ticket updates/replies.
- The UI hides forbidden edit/delete actions. Server checks are authoritative (403 Forbidden).

## Complete backoffice audit trail

- Creates, updates and deletes save JSON snapshots of all exposed fields before and after the operation.
- A field-by-field diff is included, preserving `null` and prior values.
- Ticket status changes and replies are recorded with their previous and current state.
- Passwords, password hashes, avatar bytes and secrets are excluded.
- The audit API is paginated in pages of 50 entries; the UI displays detailed before/after values.
- Old legacy free-text entries remain readable but cannot be retroactively expanded.

## Frontend

- Glossary expanded to 46 Italian terms.
- Native select controls are styled consistently with the Figma palette (their opened popup can still use OS-specific rendering).
- Every modal using `aria-modal`/the common modal backdrop locks page scrolling; internal modal content remains scrollable.
- Live battle popup shows an accumulating timeline, one new row every 500 ms, with auto-scrolling.
- The history page offers a "Rivedi replay" button that reproduces the saved timeline at the same rate.
- Victory, defeat or draw and the end reason appear at the end of the timeline.
- The replay data is the server-persisted battle history; no new game simulation occurs.

## Engine

- The stand-alone Java battle simulation moved from `com.wrinklewars.game`
  to `com.wrinklewars.engine`.
- `engine/BaseGameEngine.java` has no dependencies on Spring, repositories, controllers or the database.
- The isolated deterministic engine compiles with Java 21.
- Its test import was updated, along with the old record accessor `motivo()` to `reason()`.

## Validation performed

- Parsed 128 Java sources with the Java compiler parser (0 syntax diagnostics).
- Parsed all 18 JavaScript and JSX files with the TypeScript JSX parser (0 syntax diagnostics).
- Compiled the isolated engine and passed a deterministic smoke test.
- Added tests for permissions and audit redaction.

## Tests still to run on a development machine

```powershell
cd wrinkle-wars-backend
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

```powershell
cd wrinkle-wars-backend/frontend
npm ci
npm run build
npm run dev
```

Test with real OWNER, ADMIN, DEVELOPER and USER sessions, including direct HTTP attempts
against protected accounts. Perform browser QA for replay scrolling and all modals.

> Full Maven compilation, Vite production bundling, browser integration and PostgreSQL
> integration were not available in the packaging environment. Do not consider these
> checks passed until run locally.
