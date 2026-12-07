# Dashboard and history (BE-88)

## Group A — Economy

The existing dashboard response adds three fields: `bestStreak` (integer), `dailyCredits` (64-bit total) and `maxRewardedMatches` (integer). `rewardedMatchesToday` and the existing credit/streak endpoints retain their previous names and meanings. The dashboard retains `unopenedPacks`, `matches` and `trades` during the transition; no `packsToOpen` is added. Group B will introduce bounded, typed recent activity and history projections.

- `users.best_streak` is an additive non-null integer column with database default zero. Hibernate update can add it to populated tables without inventing a historical maximum. An order-14 startup runner raises it to the known current streak where necessary and increments the optimistic version for changed rows. Repeated execution does not lower a record. The entity's streak setter preserves both the old and new maximum, including a reset to one. Existing authenticated login takes a pessimistic account lock; the daily reward and record update share that transaction. New players start at one. No reconstructable lifetime record is claimed before the upgrade.
- `dailyCredits` is a query over the ledger, scoped to the current account and positive `DAILY_LOGIN` or `CHALLENGE_REWARD` amounts. The interval is inclusive at the start of the Rome calendar day and exclusive at the start of the next day, including daylight-saving changes. Purchases, negative movements and staff adjustments are excluded. This is earned credits, not the current balance.
- Reward slots continue to use the existing distinct-opponent policy and its shared constant. No reward amount or gameplay rule changes.
- Weekly attendance and access from an already-open session after midnight remain open design decisions for BE-87. This change does not add a weekly login table or award credits for reading the dashboard.

## Validation

Run `DashboardEconomyPostgresTest` (7), the existing `ShopConcurrencyPostgresTest` (5, with a record assertion on concurrent daily login), and the complete 250-test suite against isolated PostgreSQL. Existing users' data upgrade on a populated copy must be verified before deployment; the synthetic backfill test exercises the data update and repeat invocation, not the production DDL migration. No production database operation is performed.
