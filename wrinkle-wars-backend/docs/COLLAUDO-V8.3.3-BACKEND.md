# Backend V8.3.3 — BE-60–71

## Features and contracts

- Staff dashboard `GET /api/backoffice/dashboard?days=7` (7, 14, 30): deduplicated authenticated presence in the last two minutes, aggregate and daily metrics in Europe/Rome. Initial staff accounts are included in registrations. Paid packs have `creditsSpent > 0`; free packs cannot be distinguished from gifts in the historical schema.
- Parameterized filtering before pagination/counting in `GET /api/backoffice/data/{table}`. Users: ID, nickname, role, state; cards: ID/name, rarity/faction where applicable, state; transactions: ID and user ID. Existing archive visibility retained.
- Export `GET /api/backoffice/export/{table}`: users, elder_cards, consumable_cards, cards, credit_transactions, statistics; filters, maximum 10,000 rows, UTF-8 BOM, escaping/formula protection, permitted columns and audit. Account/transaction export limited to own account and lower ranks; no email, passwords, hashes or sessions.
- Maintenance: `GET /api/public/maintenance`, `PUT/DELETE /api/backoffice/maintenance`; Owner/Admin management, persistent `[start, end)` window, HTTP 503 for specified new game mutations. Reads, login, support, backoffice, cancellations/rejections and already started battles remain possible. Requests already admitted may finish. New maintenance_window table; UTC Instant dates.
- Announcements: nullable publish_at and expire_at in static_pages, validation and public temporal filter; FAQ and legacy announcements compatible. Local editor converts dates to ISO UTC.
- V8.3.1: concurrent self-credit and self-gift fix, lock before reading own account. V8.3.2: load readiness gate (80 cards, 3 Base packs, 228 FAQs), diagnostic log before cleanup. V8.3.3 is a frontend refinement, not a new backend application change.

## Local distribution checks (1 December 2026)

- V8.3.0: 120/121 JUnit, concurrency error identified; V8.3.1: 121/121, zero errors/failures/skips, Java 21 and PostgreSQL 17.12. Of 121, 115 were versioned and six private local-only tests.
- Upgrade V8.2.6 to V8.3.1 on a temporary database with seed data and a legacy announcement; representative data snapshot preserved. Not a production upgrade or exhaustive migration check. Back up before upgrading a real database.
- V8.3.2: 323/323 requests, zero errors with 2/5/10 local clients; at 10 clients 145.33 requests/s, p95 265 ms. This does not measure maximum production capacity.
- V8.3.1: 12/12 frontend tests and Vite build; V8.3.3: 17/17 Node tests and simulated visual verification; positive manual validation reported by the author. Frontend was not included in that backend commit.

## Historical reproduction in the backend repository

From wrinkle-wars-backend, PowerShell with Docker Desktop running and both private staff files present locally only:

```powershell
powershell -ExecutionPolicy Bypass -File .\test-v8.3.3-backend.ps1 -PreviousBackend "$HOME\Downloads\wrinkle-wars-v8.2.6-notifiche-shop\wrinkle-wars-backend"
powershell -ExecutionPolicy Bypass -File .\test-load-v8.3.0.ps1
```

The historical backend runner requires no frontend directory. The upgrade uses a separate disposable database. Do not publish STAFF-CREDENTIALS.txt, StaffBootstrapCredentialsTest.java, private ZIP archives or local reports. At that revision the workflow used only synthetic fixtures and checked 115 publishable tests. CI execution still had to be verified in the PR at the time. The checks do not certify absence of vulnerabilities or cover every possible trade race.

Issues #91–102: checkout and CI results were to be recorded in the PR before closing issues.

**Current scope:** the preceding results are historical, not the final BE-80 validation. For the current versioned 144-test suite and deferred frontend/load checks see [TESTING.md](TESTING.md). The historical runner's 121-test requirement has not been updated to the present suite.
