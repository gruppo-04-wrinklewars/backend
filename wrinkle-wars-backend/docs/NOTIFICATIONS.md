# Persistent notifications (BE-83)

The PostgreSQL `notifications` table stores a private inbox for each account. Read and unread items are retained for the lifetime of the account, including logout and deactivation. There is no player deletion endpoint and no age-based cleanup. Hard account erasure removes the recipient's inbox and nulls actor references in surviving inboxes. Foreign keys cascade recipient removal and set deleted actor, challenge, trade and publication references to NULL. Titles and messages are Italian, use generic text, and never embed account names or user-supplied publication content. `actorName` is resolved from the current actor record, not stored as a copy.

## REST contract

All calls use the authenticated session cookie. Obtain the session CSRF token from `GET /api/auth/csrf` and submit it as `X-CSRF-TOKEN` for PATCH requests. The server derives the recipient from the session, never from a client-supplied user ID. Foreign or missing notification IDs return HTTP 404. Unauthenticated requests return HTTP 401; missing CSRF tokens on writes return HTTP 403.

| Method and route | Response |
| --- | --- |
| `GET /api/notifications?page=0&size=20&unreadOnly=false` | 200: `{items, page, size, total, totalPages}`; newest first, page starts at 0, size 1–100. |
| `GET /api/notifications/unread-count` | 200: `{count}`. |
| `PATCH /api/notifications/{id}/read` | 204; idempotent, preserves first read timestamp until marked unread. |
| `PATCH /api/notifications/{id}/unread` | 204; clears `readAt`. |
| `PATCH /api/notifications/read-all` | 200: `{updated}`; number of unread rows changed for this account. |

Each inbox item includes `id`, `type`, `title`, `message`, `isRead`, `createdAt`, nullable `readAt`, nullable `actorId`, nullable `actorName`, nullable `challengeId`, nullable `tradeId`, and nullable `publicationId`. Dates are ISO-8601 instants. Do not expose internal event keys. A null reference means that the related resource or actor is no longer available, or is not relevant. Display the generic historical message and do not navigate to a missing target. Use the existing challenge, trade, publication and maintenance APIs to retrieve current details. A notification never authorizes access to its referenced resource. Poll unread count, refresh on opening the inbox, and reload after PATCH. WebSockets are not required.

## Event rules

- `CHALLENGE_RECEIVED`: recipient. `CHALLENGE_ACCEPTED`: sender. `CHALLENGE_DECLINED` and `CHALLENGE_CANCELLED`: other participant. `CHALLENGE_EXPIRED` and `BATTLE_COMPLETED`: both surviving participants.
- `TRADE_RECEIVED`: recipient of the complete proposal. `TRADE_DECLINED`: sender; `TRADE_CANCELLED`: recipient (both surviving participants for explicit legacy reconciliation). `TRADE_ACCEPTED` and `TRADE_EXPIRED`: both surviving participants. `TRADE_COUNTER_OFFERED` is retained only for historical notifications and is not generated for new trades. The persisted challenge/trade status values are unchanged.
- `ANNOUNCEMENT_PUBLISHED`: one per publication and existing non-erased account (including deactivated accounts, excluding unactivated staff), when the announcement is publicly available. FAQ pages never generate a notification. Accounts created after the effective publication time do not receive historical notifications for that publication. Immediate publication runs within the management transaction; scheduled announcements are reconciled every 30 seconds. A publication that expires entirely while the application is offline or between scans does not generate a late notification. Withdrawal detaches the reference, not the historical notification.
- `MAINTENANCE_SCHEDULED`: one notice per effective scheduling operation for existing non-erased accounts excluding unactivated staff. Historical notices remain if the window is changed or cancelled; consult the current maintenance API for authoritative information.

The scheduler also expires overdue pending challenges and trades. Event inserts use the same transaction as the gameplay transition. The unique `(user_id,event_key)` constraint and PostgreSQL `ON CONFLICT DO NOTHING` prevent duplicate events across concurrent calls, reads and restarts. Account and resource IDs are not reused. Maintenance scheduling uses a fresh opaque event key per effective change; a repeated identical schedule does not create another notice. Existing challenges/trades are not backfilled. Currently visible announcements may be reconciled on first deployment; no expired announcements are replayed.

## Schema and deployment

One new table; foreign keys to `users`, `challenges`, `trades`, `static_pages`; indices for recipient/date, unread filtering and nullable references. `is_read=false` and `read_at=NULL` for new rows; a check constraint enforces consistent read state and at most one resource reference. Native inserts explicitly initialize read state. With Hibernate `ddl-auto=update`, the table is created on startup. For a database managed externally, apply an equivalent reviewed migration before deployment. Back up production and test the upgrade on an isolated copy; do not apply changes to production during local review. No existing game table gains new columns. Retained inbox rows increase over the lifetime of an account; monitor table/index size, and use paginated queries. The scheduled scan is configurable through `ww.notifications.scan-ms` (positive milliseconds; default 30000). The scanner and gameplay use the existing database transaction and lock policies; transient transaction failures can be retried by the next scan.
