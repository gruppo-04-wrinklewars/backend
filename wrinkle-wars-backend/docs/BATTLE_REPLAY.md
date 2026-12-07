# Battle progress and replay (BE-93, group A)

The existing battle engine, scheduler, database states, reservations and reward settlement are unchanged. The HTTP boundary keeps the typed progress contract introduced in BE-84 and adds a structured persisted replay to the existing match detail.

## Challenge and progress

`GET /api/challenges/{id}` returns `PENDING` for a pending challenge, virtual `IN_PROGRESS` while an active battle exists and the persisted challenge is PENDING, and `ACCEPTED` for a persisted COMPLETED challenge. The remaining terminal challenge statuses are unchanged. `GET /api/challenges/{id}/progress` instead returns `IN_PROGRESS` or `COMPLETED`. The latter requires persisted completion, not just the expiration of the expected animation time. No state enum or DB value is changed.

Progress returns id, status, startedAt, finishesAt, visibleTurns, totalTurns, turns, isChallenger, myHouse and otherHouse. The existing timeline reveals at most one elapsed turn per 500 ms, capped by the stored total and available log. Before the first turn both houses are 20; afterward house points come from the last visible turn. `outcome`, `winnerId` and `reason` are absent while pending, even if the expected end time has passed. No seed, full replay or precomputed final-result fields are returned by running progress. The elapsed prefix is canonical: player = challenger (A), opponent = challenged (B); the frontend uses `isChallenger` to orient it. `myHouse`/`otherHouse` already reflect the viewer. Completed progress returns the full available log and result. Historical matches without an active battle record are read through the match detail, not through progress.

## Match detail

`GET /api/matches/{id}` requires authentication and participant membership. Missing id returns 404 (Partita non trovata), another player's match returns 403, and a match not yet completed returns 409. Existing metadata, viewer-relative house totals and outcome, nullable winnerId, mode, seed, numeric `turns` count and completion timestamp `createdAt` are preserved. `winnerId=null` can represent a draw or an erased winner; use `outcome` as authoritative. No other user's identity or physical card instance identifiers are added.

The additive `replay` object has `seed`, `engineVersion`, `startedAt` (persisted acceptedAt), `completedAt` and a typed `turns` array. The seed and times are persisted match metadata. Each `BattleTurn` includes turn number, rounds, canonical player/opponent house points, and damage to each house. Each `BattleRound` has both card model names and IDs, attack values and remaining HP. All known current engine log fields are retained; missing legacy round/turn fields stay absent, and a missing legacy turns array is represented as an empty array, not invented events. The top-level `turns` count is the persisted count, which can differ from the available legacy log length. No historical log is rewritten or simulated again.

`historyJson` is still the existing JSON-encoded string and is deprecated for frontend migration; it also preserves any extra legacy log fields not represented by the typed replay. New clients should consume `replay.turns` directly, using `isChallenger` to orient the canonical A/B values. The compatibility string is not removed by this task. Summary/history and dashboard endpoints still omit the replay and seed; no replay is exposed before settlement. No frontend or rulebook edit is made.

## Verification

`BattleReplayHttpPostgresTest` covers HTTP authorization and error codes, elapsed prefixes, no premature result, challenge/progress status distinction, metadata, canonical orientation, legacy omissions, erased winner, engine-generated log fidelity and Swagger/OpenAPI. Existing player API, dashboard history, engine and erasure tests remain enabled. The backoffice audit is group B. Only synthetic accounts and a disposable PostgreSQL database are used.
