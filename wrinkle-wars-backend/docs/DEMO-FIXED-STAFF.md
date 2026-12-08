# Fixed demo staff credentials

For an isolated presentation environment only, set the backend environment variable
`WW_DEMO_FIXED_STAFF=true`. It defaults to false. Configure staff credentials through
`STAFF-CREDENTIALS.txt` (server-side). Never embed credentials in the frontend or commit
real passwords. Do not use shared demonstration credentials in a public deployment.

When enabled, provisioned OWNER, ADMIN and DEVELOPER bootstrap accounts use the configured
email and password directly, without first-login setup. Existing bootstrap identities use
the configured credentials on startup; this may replace personalized credentials, so enable
this mode only on a demonstration database. Passwords remain BCrypt hashes. Changing
password, recovering password, activation and changing login email are rejected for fixed
bootstrap identities; normal players retain their existing account operations. Existing
role changes, suppressed roles and inactive/deleted accounts are not reversed by demo mode.

If disabled, the existing onboarding and password policies remain in force. Disabling the
mode does not undo credentials or the setup flag already applied to the demo database.

### Backend-only Docker Compose

The existing read-only bind mount of `./STAFF-CREDENTIALS.txt` provides the
configured credentials at `/app/STAFF-CREDENTIALS.txt`; the Docker image does not
need to include the local file. To enable the demonstration policy locally, set
`WW_DEMO_FIXED_STAFF=true` in the shell or an untracked Compose `.env` file and run
`docker compose up -d --build backend`. Leave the flag unset for ordinary onboarding.
Only disposable CI and review environments should substitute synthetic fixtures.
Existing database volumes must not be deleted to change the credential source.
