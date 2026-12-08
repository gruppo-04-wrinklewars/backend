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
