# Wrinkle Wars V8.1.1 — Physical account erasure

Based on V8.1.0. The `users` row is physically deleted, not renamed or deactivated. Private account resources (password hash, profile, avatar, owned copies, decks, unopened purchases, credit ledger, consents and support records) are deleted. Related personal audit records are removed. A surviving account keeps shared match and trade records with detached participant references and the display name `Account eliminato`. Card ownership already transferred to other accounts is not revoked. Pending requests are cancelled and their reservations released before removal. A battle already running continues from its precomputed log. The remaining participant's result and daily reward eligibility are retained. When neither participant remains, shared records are deleted.

A detached winner flag distinguishes an erased opponent's victory from a draw. An opaque per-survivor, per-completion-day grouping key, generated with a random secret that is discarded, preserves the anti-abuse daily-slot count without keeping the former account ID. A non-personal role-level bootstrap suppression flag prevents automatic re-creation of an erased bootstrap staff account on restart. Legacy V8.1.0 anonymous user rows are physically removed on startup. No replacement user is created.

The application uses nullable historical references with existing foreign keys. The startup migration relaxes seven previous NOT NULL constraints explicitly after Hibernate schema update, before staff bootstrap. Keep `DDL_AUTO=update` for the first run. **Back up the database before updating**; restore only if necessary, since backups may retain old data. No reset is intended. External database backups and infrastructure logs are outside the application deletion transaction. The migration has not been executed against the user's real PostgreSQL database.

## Verification

From `wrinkle-wars-backend`:

```powershell
.\mvnw.cmd clean test
```

`ErasedMatchHistoryTest` exercises detached winner/slot semantics. `AccountErasurePostgresTest` is opt-in and must be run against a disposable PostgreSQL database, not the production or class demo database. Create an empty database (e.g. `wrinklewars_erasure_test`) and configure the credentials first:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/wrinklewars_erasure_test"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="root"
$env:WW_ERASURE_DB_TEST="true"
.\mvnw.cmd "-Dtest=AccountErasurePostgresTest" test
Remove-Item Env:WW_ERASURE_DB_TEST
Remove-Item Env:DB_URL
```

Check deletion from profile and backoffice, pending request cancellation, surviving card reservations, replay of completed and active matches, defeat versus draw, and daily slots. Verify `SELECT * FROM users WHERE id = <erased id>` returns zero rows. Restart and confirm that an erased bootstrap staff account is not re-created. Manual browser and multi-user concurrency tests remain necessary.
