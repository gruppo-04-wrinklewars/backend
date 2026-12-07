# Catalog artwork (BE-85)

## Storage and identifiers

`card_images.card_id` is both the primary key and a foreign key to `cards.id`; `pack_images.pack_id` is both the primary key and a foreign key to `card_packs.id`. Each model has zero or one image. Both tables contain `image_data BYTEA NOT NULL`, `image_type VARCHAR(30) NOT NULL`, and `updated_at` (UTC instant, not null). The database checks the allowed MIME types and nonempty size up to 10,485,760 bytes; deletion of a parent cascades to its image. The existing Hibernate schema mechanism creates the two additive tables; there is no general migration, alteration of the avatar columns, or production data operation in this group. Parent model entities have no inverse image association. `CatalogService.all` retrieves a scalar set of image IDs; the detail, shop, purchases and administrative archive use scalar count/existence projections. Image entities are fetched only by the explicit binary read or mutation. Generic archive access to these tables is forbidden.

The global card catalog ID is not the subtype ID. The staff card endpoint resolves an `elder_cards` or `consumable_cards` subtype ID to the global card model ID. Pack image operations use the pack model ID (not the purchase ID). Models may be retired without losing their artwork; existing history and ownership are unaffected.

## HTTP

| Method and path | Contract |
| --- | --- |
| GET /api/images/cards/{id} | Public global card model image; 200, actual raster Content-Type, bytes, ETag; 304 for a matching If-None-Match; 404 if absent |
| GET /api/images/packs/{id} | Same, for pack model ID |
| PUT /api/backoffice/catalog/{kind}/{id}/image | Staff only; multipart field `image`; 204 empty |
| DELETE /api/backoffice/catalog/{kind}/{id}/image | Staff only; 204 empty, idempotent when model exists but image is absent |
| PUT /api/backoffice/packs/{id}/image | Staff only; multipart field `image`; 204 empty |
| DELETE /api/backoffice/packs/{id}/image | Staff only; 204 empty, idempotent when model exists but image is absent |

Image writes require a valid session, the current OWNER, ADMIN or DEVELOPER role, and CSRF. They reuse the existing backoffice authorization and service checks. Parent row locks serialize concurrent first inserts, replacements and deletes, even if an image does not yet exist. Binary writes and audit metadata are in one transaction. Audit records store type, byte count, SHA-256 and UTC update timestamp, never bytes/base64 or an uploaded filename. No generic writes are enabled. Missing models return 404, invalid card kind 400. A successful image GET is public with `X-Content-Type-Options: nosniff`; a strong SHA-256 ETag is computed from the actual stored bytes, not a filename or timestamp. Conditional requests also support weak comparison and lists through Spring WebRequest. The same URL survives replacement. `Cache-Control: no-cache, public` permits caching but requires revalidation on reuse, avoiding the proposed one-hour stale period on an unversioned URL. The conditional GET currently reads the requested image bytes before calculating its ETag; ordinary JSON catalog requests do not read bytes. Missing images return a localized problem response, not an external redirect. A proxy must preserve the MIME type, ETag and cache headers.

`CardData.imageUrl` (including pack opening), `PackData.imageUrl`, `PurchaseResult.imageUrl` and administrative card/pack rows are `/api/images/cards/{globalId}` or `/api/images/packs/{packModelId}` when an image exists, otherwise null. Create a card or pack without an image, then upload it. The optional deprecated JSON `imageUrl` input still validates an absolute HTTP/HTTPS URL if supplied, and null clears that legacy column; it is not fetched, served, or reflected in response URLs. The original columns are retained temporarily for internal compatibility. Changing a legacy URL does not change uploaded artwork. The frontend must handle missing images and relative backend URLs in the integration phase.

## Validation and operational limits

- 10 MiB (10,485,760 bytes) maximum catalog image; global multipart request maximum 12 MiB. The avatar controller still enforces 2 MiB, PNG/JPEG and its existing resizing logic. A reverse proxy must allow 12 MiB; Nginx in the parent repository is a separate coordinated change.
- Static PNG, JPEG, WebP only; verify signature/structure, detected format, explicit MIME consistency (generic octet-stream permitted), header dimensions 16–4000 pixels on each side before full decoding, and successful actual ImageIO decoding. PNG CRC and termination are checked; animated PNG/WebP, malformed containers, other formats and invalid decoder results are rejected. WebP uses TwelveMonkeys `imageio-webp` 3.15.3. One concurrent full-size catalog decode is allowed per JVM; if busy, a safe 503 asks the caller to retry. The upload is bounded before reading bytes, and decoded pixel count is at most 16 million. This is not a general request-rate limit.
- Preserve validated original bytes, dimensions, aspect ratio and transparency, with no lossy transcoding or upscaling. This does not claim that all metadata is stripped; the server does not interpret uploaded text metadata or dereference URLs. Store only allowed raster types and serve with nosniff. No uploaded filename is used for a filesystem path. A malformed image or dimensions return 400, an unsupported or mismatched format 415, over-limit catalog file or multipart request 413. Missing part returns 400. Unhandled failures remain subject to the existing framework fallback.

## Seed and remaining work

The importer is implemented independently of the real assets. The verified frontend `main` ref `d169fcda6ba6757f9f10faf5500c8c4466bf6449` contains 15 card artworks and four pack images, which the project owner identified as outdated. **Do not import that revision.** The updated set is expected to contain all 65 elder cards; the 15 consumable images and updated pack images must be confirmed separately. Retro, banners, logos, avatars and icons are excluded.

### Prepare from a reviewed frontend revision (no database or frontend writes)

From the backend application directory, with Git and Python 3 available:

```powershell
git clone --branch main --single-branch https://github.com/gruppo-04-wrinklewars/frontend.git ../frontend-artwork
# Inspect the committed image set and pin the approved revision.
$frontendCommit = (git -C ../frontend-artwork rev-parse HEAD).Trim()
python tools/prepare_catalog_artwork.py --frontend ../frontend-artwork --ref $frontendCommit
# Only after checking all associations and confirming that the actual files are current:
python tools/prepare_catalog_artwork.py --frontend ../frontend-artwork --ref $frontendCommit --write
```

The first invocation only checks; it never creates files. The tool reads Git tree/blob objects, not local modifications, and prints source paths, exact model names, byte counts and SHA-256 digests. It requires all 65 unique elder names from the original CSV. A numeric filename prefix is ignored for identity: the name is authoritative; explicitly defined aliases (for example `Notaio` -> `Notaio Cesare`) are checked against the CSV. Unknown or duplicate names, missing cards, nonregular tracked files, invalid signatures and files over 10 MiB abort preparation without a partial bundle. The tool is not an art-content recognizer: a human still needs to confirm the mappings and artwork revision. Use `--include-packs` in **both** commands only when the four pack images are confirmed current; the Italian filenames map to the exact model codes. The output directory must not already exist. To stage a later enlarged bundle, regenerate it in a fresh checkout after explicitly reviewing/removing the previous bundle; never treat it as a mechanism for replacing staff artwork. No runtime GitHub dependency or automatic remote download is added.

### Packaged seed and restart behavior

`--write` creates `src/main/resources/catalog-artwork/` containing original binary files and `manifest.tsv` with the frontend commit, kind (`ELDER`, `CONSUMABLE` or `PACK`), exact database model name/code, safe local filename and SHA-256. Review and test that directory before committing it. The startup runner (order 15, after catalog initialization) processes the optional classpath manifest; if it is absent, startup performs no import and creates no markers. A present bundle is processed in a single transaction using the model name and subtype, not CSV or filename IDs. The actual persisted ID determines the image foreign key. Files are bounded, checked against the manifest digest, and fully decoded by the existing validator; a missing or invalid required file, unknown/ambiguous model or malformed manifest rolls back the batch. The binary entity is detached after each flush to bound persistence-context memory. Existing or already protected images are not loaded or decoded by the seed. The test profile explicitly disables automatic bundled seed; `ww.catalog-artwork.seed-enabled=false` can also disable it for isolated startup scenarios.

Under the same parent write lock used by staff operations, the seed records internal per-model markers (`ww-catalog-image-card-{id}` or `ww-catalog-image-pack-{id}`) in the existing `static_pages` table, following the established seed-marker convention. No additional schema is required; the markers contain no binary or personal data and are excluded from public FAQ/announcement and backoffice publication reads. A previously existing image or a prior group-A image audit entry is preserved, and all later staff image writes/deletions establish protection in their own transaction (including a deliberate DELETE of an already absent image). Restart never restores a processed or staff-managed image. An old pre-marker deletion with no surviving audit evidence cannot be inferred. Staff can still explicitly upload an image. Import errors do not silently substitute external or obsolete artwork.

**Pending real-artwork validation:** the original bundle is deliberately absent in this change. When the frontend commits the updated 65 images, prepare them, review the manifest and verify actual decoding, storage and binary GETs plus a second startup on an isolated PostgreSQL database before committing the asset bundle. The proxy setting, frontend integration, actual storage budget and deployment remain separate. No operation against a production database is part of this task.

## Regression

Run `CatalogImageHttpPostgresTest` and the complete isolated PostgreSQL suite. The HTTP tests use real PNG/JPEG generated in memory and a real lossless WebP fixture, not file extension checks. They verify 200/304/404, replacement/deletion, actual type, staff/player/CSRF, upload limits, model ID mapping, no binary catalog entity loads, FK cascade, audit and OpenAPI. MockMvc tests verify the application size guard and configuration; a live servlet/proxy limit test is a separate integration check. Use [TESTING.md](TESTING.md). No user image is used in test fixtures. `CatalogImageSeedPostgresTest` adds 12 tests (including 69 synthetic assets, committed independent invocations, staff replacements and deletions, old audit records and transaction rollback). The eight Python tests use temporary synthetic Git repositories, including rejection of the incomplete 15-card set and verification of the full 65/69-file mapping. See [TESTING.md](TESTING.md).
