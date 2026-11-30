# English-schema and package refactor notes

## Changes

- Renamed JPA entity classes, repositories, services, controllers, DTOs, identifiers and PostgreSQL tables/columns to English.
- Moved pure battle simulation to `game/BaseGameEngine.java`.
- Kept application logic in services; moved session and backoffice authorization to `security/`.
- Updated React API fields and technical status codes to English; visible player copy is still Italian.
- Updated the first-login staff forms to use `name`, `surname`, `oldPassword`, `newPassword`, and fixed credentials from `STAFF-CREDENTIALS.txt`.
- Replaced missing/broken navigation icons with the original Figma icon sprite exports and rendered backgrounds with CSS.
- The existing card CSV, Italian card names and lore are untouched.

## Limitations and required checks

The refactor was validated using Java syntax parsing and JSX parser checks. This environment cannot resolve the project Maven dependencies, run a real PostgreSQL instance, or perform a Linux Vite production build. **Compilation, test execution and full user-flow validation are still required on the target Windows machine.**

Run:
```powershell
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
cd frontend
npm ci
npm run build
npm run dev
```

Test in particular: creating an account (privacy accepted), three free starter packs, 15-card starter deck, first staff login, opening packs, simultaneous trades, challenges, battle history, support tickets, and CRUD in backoffice. If Spring Data rejects any renamed derived-query methods, correct them against the relevant English JPA field names.
