# Direct card trades (BE-95)

## API contract

All operations require an eligible authenticated session. Mutations require the session CSRF token. The frontend and rulebook are not changed in this task.

`POST /api/trades` accepts the following required proposal fields (illustrative IDs):

```json
{"recipientId":25,"offeredCardId":124,"requestedCardId":13}
```

`offeredCardId` is the sender's own physical instance. `requestedCardId` is the other player's catalog model, never a physical identifier. All three are required positive integers. The backend checks both players and availability, reserves only the offered copy and records one requested model with quantity 1. The proposal expires 72 hours after submission. Only one outgoing pending proposal is allowed; self-trades and credit exchanges are prohibited.

| Endpoint | Authorized participant | Result |
| --- | --- | --- |
| `GET /api/trades` | Session owner | Participant-scoped history |
| `GET /api/trades/{id}` | Sender or recipient | Participant-scoped detail |
| `POST /api/trades` | Sender | PENDING complete proposal |
| `POST /api/trades/{id}/accept` | Recipient only | ACCEPTED and atomic transfer |
| `POST /api/trades/{id}/reject` (`decline` alias until BE-92) | Recipient only | DECLINED and release |
| `POST /api/trades/{id}/cancel` | Sender only | CANCELLED and release |

The `counter` endpoint is removed. Scheduled expiry produces EXPIRED and releases the offer. Repeated authorized rejection or cancellation of the same terminal state is idempotent. Acceptance of an already accepted, expired or otherwise closed proposal is rejected. Missing/invalid fields: 400; absent or revoked session: 401; forbidden actor: 403; missing target/trade: 404; unavailable cards, terminal or incompatible state: 409. Ineligible targets are hidden on creation. A participant deactivated after submission prevents acceptance. Maintenance continues to block creation/acceptance while permitting reads, rejection and cancellation.

The response contains id, senderId, recipientId, senderName, recipientName, status, offeredModelId, requestedCardId, createdAt, expiresAt, acceptedAt and completedAt. Times are ISO-8601 instants. `offeredCardId` is nullable and visible only to the viewing sender while they own the copy. Historical `counterOfferedCardId` and `counterOfferedModelId` are retained as deprecated nullable fields; the physical reference is returned only to the viewing recipient while they own the copy. New trades never populate those counteroffer fields. `COUNTER_OFFERED` can only represent a pending legacy counteroffer before reconciliation; new proposals use PENDING, ACCEPTED, DECLINED, CANCELLED and EXPIRED. Erased participant IDs are null and names are `Account eliminato`; deactivated participant nicknames remain unchanged.

## Availability and transactions

Use BE-90 to display available models and quantities. A requested model is advisory until acceptance. The server chooses the highest eligible physical ID for that model deterministically, using the same quantity protection for saved decks, trade locks and active battles. A pending challenge alone does not add a reservation. The sender's reserved copy and the recipient's selected copy are checked again after locking the participants in ascending account ID order, the trade and the physical rows in ascending ID order. A participant-ID projection avoids carrying an unlocked trade entity into the acceptance transaction. Only then is the accepted copy link written, ownership changed and exactly two transfer-history rows recorded, with notifications in the same transaction. If a copy became unavailable, 409 leaves the pending offer reserved; no partial transfer or accepted link is written. The proposal may be rejected, cancelled or expire. Trade expiration and erasure retain the existing terminal semantics. No engine change or new table/column is required.

## Legacy transition — explicit approval before deployment

Old open proposals without a requested model (or with a pre-existing accepted/counteroffer row while still PENDING) are incompatible and must never be treated as consent to a direct trade. `SocialService.cancelLegacyPendingTrades()` is an idempotent transaction that cancels these open proposals, releases their still-owned trade-locked copies (including legacy counteroffer reservations), and emits one cancellation notice per surviving participant. Closed history, existing links and historical notifications are preserved. No new counteroffer notifications are emitted. Until reconciliation, incompatible old proposals cannot be accepted and can be rejected, cancelled or expired normally.

The startup runner `legacyTradeUpgrade` is disabled by default. For an explicitly authorized test on an isolated database copy, enable `WW_TRADES_CANCEL_LEGACY_PENDING=true` (or `-Dww.trades.cancel-legacy-pending=true`) for that startup only. Back up the copy, run twice, compare old/new pending and closed rows, reservations and notices, and verify no transfer-history additions. The JUnit suite exercises both legacy variants, closed history, new proposals and repeat execution on disposable PostgreSQL. Do not enable this on production without separate approval and a validated backup/rollout plan.

The 18 trade FAQs (slugs 172–189) retain their order and three-level grouping hierarchy with updated group names. A separate marker `ww-faq-be95-trades` upgrades only unchanged previous seed rows, preserving staff edits, publication metadata and withdrawals. Edited rows are logged for staff review. The previous registration marker is unchanged.

Frontend search found no direct `counterOffered`/`counter` references in the indexed snapshot; full frontend integration is deferred. This API change requires the frontend to send the new payload and present recipient-only actions. The rulebook still describes the former process until separately revised. See [TESTING.md](TESTING.md).
