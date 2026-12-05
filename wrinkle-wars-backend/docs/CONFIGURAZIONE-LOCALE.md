# Local backend configuration

Configuration imported from V8.2.0 in BE-04 and BE-05. Game services and entities were scheduled for later tasks. This document preserves that historical configuration description; see the current README and TESTING.md for current instructions.

## Profiles

- Default: local PostgreSQL at `localhost:5432`, database `wrinklewars`. Create the database before startup. `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` and `DDL_AUTO` were already provided by V8.2.0; those tasks added no application variables.
- `docker`: PostgreSQL at `db:5432` on the internal Compose network. The Dockerfile and full Compose configuration were scheduled for BE-44. Credentials are demonstration values for isolated local environments, not publicly exposed services.
- `https`: enables the Secure session cookie flag. Requires configured HTTPS; does not create a TLS certificate and should not be enabled for normal local HTTP.
- `test`: available only in test sources; defaults to in-memory H2 and does not modify the game database. For PostgreSQL validation, override URL, username, password and dialect using JVM properties and a dedicated temporary database.

## Verification

The original smoke check used `mvn -B clean test` for startup, H2 connectivity and JSON serialization. For dedicated PostgreSQL verification, use `WrinkleWarsBackendApplicationTests` with `-Dspring.datasource.url`, `-Dspring.datasource.username`, `-Dspring.datasource.password` and `-Dspring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect`. Never use the game database. For the complete current suite, follow [TESTING.md](TESTING.md), including synthetic staff fixtures.

The main configuration retained `ddl-auto=update` as in V8.2.0; no Flyway migration was added in those tasks. Session settings, API errors, JDBC time zone and maximum file sizes were carried over from the original version.
