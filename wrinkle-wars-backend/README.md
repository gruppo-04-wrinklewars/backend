# Wrinkle Wars — React / Spring Boot / PostgreSQL

A school-project digital collectible card game. All source code, package names, SQL identifiers and API fields use English. **All player-facing UI remains in Italian.** The original card names, descriptions and lore are Italian game content and are intentionally unchanged.

## Prerequisites

- Java 21, Maven wrapper (`mvnw.cmd` or `./mvnw`)
- PostgreSQL 17
- Node.js 20+ and npm

## Fresh database (intentional destructive reset)

Back up or export the old DB first. With a PostgreSQL administrator connection, run the following **only when you really want to erase all existing game data**:

```sql
DROP DATABASE IF EXISTS wrinklewars WITH (FORCE);
CREATE DATABASE wrinklewars;
```

The resulting schema is built from English JPA entities. There is no old-schema migration. Keep `spring.jpa.hibernate.ddl-auto=update` so data is preserved on future restarts.

## Backend startup (PowerShell)

From `wrinkle-wars-backend/`:

```powershell
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="YOUR_POSTGRES_PASSWORD"
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

Backend: http://localhost:8080; API: `/api`; Swagger UI: http://localhost:8080/swagger-ui.html.

## Frontend

In a second terminal from the frontend checkout (see https://github.com/gruppo-04-wrinklewars/wrinkle-wars):

```powershell
npm ci
npm run dev
```

Open http://localhost:5173. The frontend uses React/Vite and a development proxy to the Java backend.

## Demo staff accounts

Obtain local demo credentials privately from the project maintainers. The three fixed initial accounts use `@staff.com` and force staff onboarding **within login** (name, surname, personal email and a new password). Do not publish these passwords on an Internet-facing server.

## Architecture

See [architecture](docs/ARCHITECTURE.md) and [local configuration](docs/CONFIGURAZIONE-LOCALE.md).

## Current scope

Base battles, inventory, pack opening, decks, card trades with counteroffers, history, FAQ, privacy, support and staff backoffice are implemented. The Ailments / Acciacchi consumable variant is documented in the catalog but not enabled.

## Verification

Java source parsing and React source parsing have been checked. **A complete Maven build, live PostgreSQL integration and Vite production build were not possible in the packaging environment.** Run `mvnw.cmd clean test` and `npm ci && npm run build` locally before treating this as production-ready.

## V8.2.0 — local Docker and maintenance

Read [CHANGELOG-V8.2.0.md](docs/CHANGELOG-V8.2.0.md) for the implemented maintenance changes, Docker Desktop commands, verification steps and limitations. From this directory run `docker compose up --build -d` for a separate local stack. Game: http://localhost:5173; Swagger: http://localhost:8080/swagger-ui.html. The Compose database uses its own persistent volume. Do not use `docker compose down -v` to stop it unless you intend to delete all Compose game data.

## Backend repository scope

This repository contains the backend only. Frontend and integrated game rules are maintained separately. The V8.2.0 changelog describes the integrated distribution, not a verified build of this branch. Backend-only Compose is provided by BE-44; start the frontend separately. Final build, integration tests and PR review remain pending. The published BE-43 test suite excludes the credential-bearing test class.
