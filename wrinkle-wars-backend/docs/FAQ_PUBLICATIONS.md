# FAQ and public publications (BE-91, group A)

`GET /api/public/publications` is the unauthenticated source of published FAQ and announcements. It returns an array of `PublicationResponse` objects: `id`, `kind` (`faq` or `annuncio`), `title`, `content`, `group`, and the additive integer `order`. No private timestamps, internal slugs or migration markers are returned.

## FAQ content and upgrades

- `faq-original.tsv` remains the four-column UTF-8 TSV of Base64 slug, title, answer and group. The 228 original FAQ slugs, titles and hierarchical groups remain unchanged. The three-level `group` string is not replaced by an enum. Registration (BE-94), three unopened Ricordi welcome packs and direct one-for-one trades (BE-95, including indirect FAQ 122) are already consistent with the earlier changes; their existing migrations are not replaced.
- BE-91 corrects answers 17, 19, 21, 22, 40, 47, 48, 51, 53, 94 and 200: optional remembered login/logout, ordinary and persistent session lifetime, available password-reset backend and its delivery dependency, revocation on deactivation/password change, avatar byte/pixel limits, unique physical deck copies and the distinction between ticket replies and password recovery email. UI integration and real recovery email delivery are not asserted as completed.
- For a fresh database the existing `ww-faq-seed-v822` runner reads the revised resource. Existing databases retain their original seed and BE-94/95 markers. The new transaction at order 43 applies only the 11 previous answers recorded in `faq-be91-previous.tsv`, matching slug, title, content and group, checking untouched creation/update timestamps and absent publication bounds under a row lock. Rows already equal to the current seed require no write. Missing rows remain absent. Staff changes or nonstandard publication bounds are retained; the warning identifies the slug, without logging its content. Staff review of conflicting answers is manual. The separate `ww-faq-be91-content` marker records completion once; never remove existing markers to force a reseed. The upgrade assumes the existing single-startup seed workflow. An upgrade on a populated isolated database is still required during BE-80; no production DB is used for testing.
- Existing authorized staff CRUD, audit, category validation and withdrawal behavior remain unchanged. A new FAQ may use the existing default group when none is supplied. Staff edits do not change the order of the original FAQ; withdrawal does not restore the page. Unrelated original answers are preserved byte-for-byte in the seed.

## Ordering and clients

Original FAQs sort by numeric rank 1–228, not lexicographic slug, creation time or edit time. New FAQs follow by creation time, then ID. Announcements follow FAQs using their existing ascending update time and ID, with inclusive publication start and exclusive expiry. `order` is the one-based position in the current array: stable for an unchanged visible set and ordering keys, but not a permanent ID or rank stored in the database. Positions may shift on withdrawal or new content. No new column or entity is needed.

The future frontend can fetch once, search question and answer locally without case/accent sensitivity, generate Category → Subcategory → Topic from `group`, and reset/filter/count the displayed subset. No frontend code is changed here. Maintenance and game-mode contract coverage is handled in group B.

## Verification

`PublicContentHttpPostgresTest` covers the fresh seed and a repeated seed run, selective upgrade and edited/withdrawn rows, deterministic original/new FAQ ordering, public contract and three-level groups, staff CRUD and permissions, announcement visibility and ordering, and OpenAPI. Existing BE-94 and BE-95 tests remain enabled. No real user, artwork or production data is used.
