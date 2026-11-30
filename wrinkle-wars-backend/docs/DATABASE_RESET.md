# Database reset for the English schema

The new schema is intentionally **not** compatible with V7.9.5 tables. You requested a fresh database. Ensure there are no valuable records before resetting.

In pgAdmin connect to a maintenance database such as `postgres`, not to `wrinklewars`, then execute:

```sql
DROP DATABASE IF EXISTS wrinklewars WITH (FORCE);
CREATE DATABASE wrinklewars;
```

Reopen Query Tool against the new `wrinklewars`. Start Spring Boot with valid PostgreSQL credentials. Hibernate `ddl-auto=update` creates the tables and `GameDataConfiguration` seeds roles, rarities, factions, the original 80 catalog entries and shop packs. `StaffConfiguration` seeds the three fixed demo accounts.

**No migration script is bundled.** Do not set `ddl-auto=create` as a permanent setting, or the database will reset on every backend restart.

Verification:
```sql
SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='public';
SELECT id, username, email, staff_setup_required FROM users ORDER BY id;
SELECT COUNT(*) FROM cards;
```
