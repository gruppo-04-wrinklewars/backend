# Daily access and weekly calendar (BE-99)

## Behavior

A qualifying access is successful player registration, eligible password login, completed staff onboarding, valid remembered login, or a request that successfully resolves an eligible authenticated identity. Account state and credential/device validity are checked before changes. A public catalog request, CSRF handshake, rejected CSRF, invalid session, or incomplete staff setup does not count. An authorized identity resolution can count as activity even if a later non-transactional business operation is rejected; it is not proof of a page view. If the enclosing transaction rolls back, its attendance and reward roll back too.

Calendar dates use Europe/Rome, including daylight-saving transitions. A browser left open but making no authenticated requests receives nothing automatically. The first valid request on the next date counts without another login; same-day requests do not add another reward. The frontend can refresh `GET /api/dashboard` when the user resumes activity. No polling, scheduler or new rate limit is introduced. The existing reward remains zero on the first day or after a gap, and three credits on a consecutive day. A gap restarts the series at one and preserves the best record. The existing `lastLoginAt` continues to be the reward cursor, and explicit logins update it; ordinary same-day requests do not write it. A backward clock correction does not move the cursor backwards. Daily login credit ledger entries use the instant selected for that attendance update.

## Persistence and privacy

`user_daily_access` has a generated ID, an account FK with `ON DELETE CASCADE`, and a non-null `access_date` SQL date. A unique constraint on `(user_id,access_date)` also supports owner/date lookups. The internal entity is not part of the generic archive or an HTTP entity response. One row per observed date is retained until account erasure. Hibernate's existing schema creation/update mechanism adds the table; there is no separate migration framework or production operation. No past dates are synthesized from old streak counts or the credit ledger. A legacy account's first observed request on an already-counted date records that date without a further reward. Actual past attendance cannot be reconstructed fully.

All new-day writes share the existing locked account transaction with the streak, credit balance and ledger. Concurrent ordinary sessions and remembered restoration serialize on the same account. The activity path rechecks a potentially stale session stamp and device validity under the account lock before writing. Same-day activity uses the existing identity checks and a read-only existence lookup. Calendar query reads only the current account and seven dates.

## Additive frontend contract

`GET /api/dashboard` keeps all twelve existing fields and adds `weeklyAccess`:

```json
{
  "weekStart": "2026-12-07",
  "today": "2026-12-08",
  "days": [
    {"date":"2026-12-07","accessed":true},
    {"date":"2026-12-08","accessed":true},
    {"date":"2026-12-09","accessed":false},
    {"date":"2026-12-10","accessed":false},
    {"date":"2026-12-11","accessed":false},
    {"date":"2026-12-12","accessed":false},
    {"date":"2026-12-13","accessed":false}
  ]
}
```

This is illustrative data, not a reconstruction of actual history. Dates are ISO calendar strings, not UTC timestamps. The array always has seven entries in Monday-to-Sunday order. `accessed:false` means no observed access, not proof that the user never accessed before deployment. Compare dates with `today` to distinguish future days. Use `streak`, `bestStreak`, `credits` and `dailyCredits` from the existing dashboard; the client must not calculate or award credits itself. `GET /api/streak` keeps its existing single-field shape. No frontend or Vite configuration change is included.

## Verification

`DailyAccessHttpPostgresTest` covers registration, same-day deduplication, simulated prior-day ordinary sessions, missed-day reset, legacy same-day observation, concurrent ordinary sessions and remembered restore, public/invalid requests, revoked sessions, Monday/Sunday and year/DST calendar boundaries, database uniqueness, erasure and OpenAPI. The simulation changes only synthetic fixtures in the isolated database, not the host clock. The full existing PostgreSQL regression, Mailpit smoke and load/Remember me restart checks remain required. The restart runner compares the synthetic account’s original attendance row IDs and dates before and after a real backend restart. A populated-schema upgrade and real browser integration are separate final validation steps.
