# Password recovery (BE-81)

## Local delivery (default in Docker Compose)

Run `docker compose up -d --build` from the backend directory with the existing authorized local staff fixture. Mailpit is started automatically and its inbox is at http://localhost:8025. No account, domain, API key or `.env` is required. The capture inbox does **not** send mail to real email addresses. All local synthetic recipients can receive reset messages there. The inbox is bound to the host loopback only, has no external relay, and is shared by local operators. Use test accounts only; never expose or reuse this inbox for production or sensitive accounts. Messages expire after one hour; tokens still expire after 15 minutes. No inbox volume is retained across container recreation.

`WW_RESET_EMAIL_PROVIDER=mailpit` explicitly selects local capture. The backend sends to the fixed Docker service URL `http://mailpit:8025/api/v1/send`. Only a localhost or 127.0.0.1 frontend origin is accepted. Compose defaults to `http://localhost:5173`. No provider key is sent to Mailpit. The original password reset HTTP endpoints, CSRF, account eligibility, limits, token digest, expiry and session revocation remain unchanged. Without frontend API wiring, use the HTTP contract below (Swagger or an HTTP client) and read the token from the local message; opening the link alone does not reset a password.

## Optional Resend delivery

Outside local Compose the default provider remains `resend`, disabled until all three environment variables are set. To opt in locally, copy `.env.example` to an ignored `.env`, select `WW_RESET_EMAIL_PROVIDER=resend`, and supply the following values to the **backend**:

| Variable | Value |
| --- | --- |
| `WW_RESET_EMAIL_API_KEY` | Resend API key with sending permissions (secret). |
| `WW_RESET_EMAIL_FROM` | Verified sender address, e.g. `Wrinkle Wars <no-reply@example.org>` (replace with your verified domain). |
| `WW_RESET_FRONTEND_ORIGIN` | Trusted frontend origin, e.g. `https://your-game.example.org` or `http://localhost:5173` for local development. No path, query or fragment. |

Never commit real keys or a populated `.env`. Resend requires a verified sending domain for arbitrary recipients; its test sender is restricted to the account owner. Disable link/open tracking. Resend uses `https://api.resend.com/emails`. No Render configuration or deployment is changed by this task. See https://resend.com/docs/api-reference/emails/send-email and https://mailpit.axllent.org/docs/api-v1/.

## Branded recovery message

The supplied Italian HTML design is stored at `src/main/resources/templates/password-reset.html`. Both providers receive HTML and a plain-text alternative. The server renders `{{nickname}}` from the account username (HTML-escaped), `{{resetUrl}}` from the configured origin and one-time token, and `{{expirationMinutes}}` from the same 15-minute TTL used for token issuance. Substitutions run in a single pass so user text cannot introduce additional template fields. The button and fallback URL point to the same fragment-based link. The message has no external images or tracking. Do not log rendered mail or delivery objects. The local Mailpit smoke verifies both message parts and performs the complete API recovery flow; the browser frontend remains a separate integration.

## REST contract

Obtain a session CSRF token from `GET /api/auth/csrf`, keep the session cookie and send the token as `X-CSRF-TOKEN` for both POST requests.

- `POST /api/auth/forgot-password`, body `{"email":"player@example.org"}`: HTTP 202 and a generic message, regardless of account existence or eligibility. Actual delivery is queued and not guaranteed by 202. HTTP 503 when email is not configured; HTTP 429 for throttling or a full queue.
- Email links point to `/nuova-password#token=...`. The frontend must read the token from the URL fragment, remove the fragment using `history.replaceState`, keep the token only in memory and submit it with the new password. Do not send it to analytics or log it. Confirm the two password fields on the frontend.
- `POST /api/auth/reset-password`, body `{"token":"<received token>","newPassword":"<new password>"}`: HTTP 204 on success, HTTP 400 for malformed/expired/used tokens or invalid password, HTTP 429 for excessive attempts. Redirect to login and fetch a new CSRF token if necessary. No automatic login.

## Persistence and protection

Two nullable columns on `users` hold the SHA-256 token digest (unique) and expiry. Existing rows need no backfill; Hibernate `ddl-auto=update` adds the columns/constraint. For a database managed with schema validation, deploy an equivalent reviewed schema migration first. Back up and test against an isolated copy before production deployment. No real credentials or raw recovery tokens are persisted. Account row locks serialize issue and reset; a new request replaces an older token, with a one-minute per-account cooldown and a 15-minute expiry. Credential, email, role, account availability and onboarding changes clear recovery state. Deleted accounts lose their recovery state with the account row. Password hashes use the existing BCrypt encoder and existing session stamps revoke old sessions.

The queue is bounded (64 waiting requests); per-network-address limits are 5 requests and 20 reset attempts per ten minutes in one backend process. With `WW_RESET_TRUSTED_PROXY` unset, the actual connection peer is the limit key, and all forwarded headers are ignored. When explicitly set to a single numeric proxy IP, only that exact peer may supply the single numeric `X-WW-Client-IP` header. Missing, duplicate or invalid headers from the trusted peer return HTTP 400. IPv4 and IPv6 literals are canonicalized; hostnames, CIDR lists and arbitrary forwarded chains are not accepted. Limits reset on process restart; no forwarded headers are blindly trusted. Mail delivery occurs after commit in a bounded worker, and unknown accounts follow the same HTTP response path. No durable mail queue is provided. If delivery fails, the user may request a new link after the cooldown. The email provider necessarily receives the email address and one-time link; review its data protection settings before enabling real delivery.

Staff still awaiting initial activation, inactive accounts and deleted accounts are ineligible. Activated staff can recover their passwords using their configured email.

New passwords use the shared BCrypt policy: at least eight characters and at most 72 UTF-8 bytes. Invalid input does not consume a valid recovery token.

### Trusted proxy deployment contract

The deployment must isolate the proxy-to-backend network, assign the proxy the configured IP exclusively, and overwrite `X-WW-Client-IP` with the proxy's immediate client address on every API request. Do not configure the entire Docker network, a shared NAT address or an untrusted proxy as trusted. Spring automatic forwarded-header handling is disabled so the connection peer is not replaced before the check. The resolver applies only to password recovery, not to other endpoints or authentication. A multi-hop external deployment needs a separate reviewed trust configuration; this change does not configure Render. Limits remain 5 requests and 20 reset attempts per ten minutes.
