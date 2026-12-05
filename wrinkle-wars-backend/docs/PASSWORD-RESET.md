# Password recovery (BE-81)

Recovery uses an HTTPS transactional email API (Resend). It is disabled until all three environment variables are set on the **backend**:

| Variable | Value |
| --- | --- |
| `WW_RESET_EMAIL_API_KEY` | Resend API key with sending permissions (secret). |
| `WW_RESET_EMAIL_FROM` | Verified sender address, e.g. `Wrinkle Wars <no-reply@example.org>` (replace with your verified domain). |
| `WW_RESET_FRONTEND_ORIGIN` | Trusted frontend origin, e.g. `https://your-game.example.org` or `http://localhost:5173` for local development. No path, query or fragment. |

Use Render environment variables or pass these variables into the local backend container; do not commit real keys or a populated `.env`. Verify a sending domain and disable email link/open tracking for recovery messages. Render's free web services restrict common SMTP ports; this implementation uses `https://api.resend.com/emails` instead. See https://resend.com/docs/api-reference/emails/send-email and https://render.com/docs/free.

## REST contract

Obtain a session CSRF token from `GET /api/auth/csrf`, keep the session cookie and send the token as `X-CSRF-TOKEN` for both POST requests.

- `POST /api/auth/forgot-password`, body `{"email":"player@example.org"}`: HTTP 202 and a generic message, regardless of account existence or eligibility. Actual delivery is queued and not guaranteed by 202. HTTP 503 when email is not configured; HTTP 429 for throttling or a full queue.
- Email links point to `/nuova-password#token=...`. The frontend must read the token from the URL fragment, remove the fragment using `history.replaceState`, keep the token only in memory and submit it with the new password. Do not send it to analytics or log it. Confirm the two password fields on the frontend.
- `POST /api/auth/reset-password`, body `{"token":"<received token>","newPassword":"<new password>"}`: HTTP 204 on success, HTTP 400 for malformed/expired/used tokens or invalid password, HTTP 429 for excessive attempts. Redirect to login and fetch a new CSRF token if necessary. No automatic login.

## Persistence and protection

Two nullable columns on `users` hold the SHA-256 token digest (unique) and expiry. Existing rows need no backfill; Hibernate `ddl-auto=update` adds the columns/constraint. For a database managed with schema validation, deploy an equivalent reviewed schema migration first. Back up and test against an isolated copy before production deployment. No real credentials or raw recovery tokens are persisted. Account row locks serialize issue and reset; a new request replaces an older token, with a one-minute per-account cooldown and a 15-minute expiry. Credential, email, role, account availability and onboarding changes clear recovery state. Deleted accounts lose their recovery state with the account row. Password hashes use the existing BCrypt encoder and existing session stamps revoke old sessions.

The queue is bounded (64 waiting requests); per-network-address limits are 5 requests and 20 reset attempts per ten minutes in one backend process. Behind a reverse proxy, `getRemoteAddr()` can be the shared proxy address; configure trusted proxy handling separately before scaling. Limits reset on process restart; no forwarded headers are blindly trusted. Mail delivery occurs after commit in a bounded worker, and unknown accounts follow the same HTTP response path. No durable mail queue is provided. If delivery fails, the user may request a new link after the cooldown. The email provider necessarily receives the email address and one-time link; review its data protection settings before enabling real delivery.

Staff still awaiting initial activation, inactive accounts and deleted accounts are ineligible. Activated staff can recover their passwords using their configured email.
