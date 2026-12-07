# Backoffice HTTP contracts (BE-84, group B)

The API contract remains **8.4.0**, covering both groups of BE-84. The HTTP boundary uses typed request/response DTOs for dedicated operations, while the existing transaction, audit, validation and authorization services remain unchanged. The archive is intentionally dynamic. No database migration or frontend modification is required.

## Fixed responses

| Endpoint (under `/api/backoffice`) | HTTP response |
| --- | --- |
| GET /me | BackofficeMe: id, role, username |
| GET /dashboard?days=7 | BackofficeDashboard: existing counts, `days` of StatisticsDay, today's newUsers/battles/paidPacks. 7, 14 or 30 days; dates are Europe/Rome calendar dates (`YYYY-MM-DD`). |
| GET /tables | ArchiveTable[]: existing column metadata and capabilities, plus computedFields |
| GET /data/{table} | ArchivePage: items, page, size, total, totalPages |
| PUT /users/{id}/role, /users/{id}/active | AccountMutation: roleId, creditBalance, active |
| PUT /users/{id}/credits | CreditMutation: roleId, creditBalance, active, reason |
| POST /users/{id}/gift, DELETE /users/{id} | 204, empty body |
| POST /catalog/{kind} | ElderCreated or ConsumableCreated; global cardId and subtype id; subtype-specific fields and original catalog properties |
| PUT /catalog/{kind}/{id} | ElderEdited or ConsumableEdited; subtype fields plus imageUrl and description |
| POST /packs | PackCreated: original pack row plus quantities keyed by rarity/category ID |
| PUT /packs/{id} | PackEdited: original pack row (no quantities) |
| POST /publications, PUT /publications/{id} | PublicationMutation: original static-page fields, including nullable publishAt and expireAt |
| DELETE /publications/{id} | 204, empty body |
| GET /tickets, GET /tickets/page | BackofficeTicket[] or BackofficeTicketPage, including typed replies |
| POST /tickets/{id}/reply, PATCH /tickets/{id}/status | TicketMutation: id (reply ID or ticket ID respectively), status |
| GET /audit, GET /audit/page | AuditItem[] or AuditPage; details remains the existing JSON-encoded string |
| PUT/DELETE /catalog/{kind}/{id}/image, /packs/{id}/image | 204; PUT multipart image; staff only; no binary audit fields |
| GET /audit/export, GET /export/{table} | Existing CSV, UTF-8, no-store, same filters, scope and export limit |
| PUT/DELETE /maintenance | MaintenanceResponse or empty 204 (group A) |

Staff roles: OWNER, ADMIN, DEVELOPER. USER is not a staff role. The server checks the current role on every call and applies existing hierarchy, ownership, self-benefit, account-state, CSRF and ticket-scope rules. DTOs and metadata never confer permissions. All audit snapshots and persisted operations remain in the existing services; CSV columns and escaping are unchanged. Ticket statuses: OPENED, IN_PROGRESS, RESOLVED, CLOSED. Ticket types: CONTACT, SUPPORT. Pack codes are dynamic. Card kind path values: `elder_cards`, `consumable_cards`; pack mode BASE or AILMENTS. Timestamps use ISO-8601 UTC strings; business-day dates are date-only. Publication status values are PROGRAMMATO, PUBBLICATO, SCADUTO.

## Dynamic archive envelope and metadata

`GET /tables` retains the existing array and metadata keys `name`, `fields`, `readOnly`, `allowCreate`, `allowDelete`. Each field keeps `name`, `type` (text, number, boolean, date), `primaryKey`, `required`, `maxLength`, `editable`, `assignedId`. Existing column metadata is not an authoritative validation or authorization specification. The additive `computedFields` list describes the existing display-row properties, their JSON type, nullable/optional flags and meaning. All tables have `__canManage`; users also have `role`, `__canAdjustCredits`, `__canGift`; elder/consumable card rows have enriched `name`, `imageUrl`, `description`; announcement rows have `publicationStatus`. Computed fields are not editable columns. Conditional fields can be absent, and nullable scalar values can be null. The row data retains the server's existing field-name keys and omission of secrets, relationships and unsupported field types. No arbitrary client-selected column access is introduced.

`GET /data/{table}` returns `items` (dynamic scalar/null objects), `page` (zero-based), `size` (1–100), `total` (number of matching rows), `totalPages` (ceiling of total/size). Table and filter allowlists, sorting, query and access semantics remain unchanged. `/tickets/page` and `/audit/page` have the same envelope with typed items; `/tickets` and `/audit` retain their existing legacy limits. Audit filters `from` inclusive and `to` exclusive are UTC instants. Archive filter values remain validated by the existing archive service. Generic POST/PUT/DELETE `/data/...` are deliberately forbidden (403 for authenticated staff with valid requests); there is no success schema for them. Use the dedicated endpoints. The row objects are not arbitrarily writable request schemas.

## Typed request bodies

Role: roleId. Credits: amount, reason. Activation: active. Gift: packId, reason. Card create: name, optional nickname/description/noteTypeId/note/active, plus factionId/rarityId/atk/hp for elders or categoryId/effectCode/effectText for consumables. Card edit: active, description. Pack create: name, displayName, description, priceCredits, mode, quantities, active; pack edit: active, description, priceCredits. The optional deprecated imageUrl input is retained only as an internal legacy field; actual images use the multipart endpoints in [CATALOG_IMAGES.md](CATALOG_IMAGES.md). Returned imageUrl is relative or null. Quantities is an object keyed by positive rarity ID (BASE) or category ID (AILMENTS), with integer quantities 0–5, total 5 or 3 respectively. Publication: kind (`faq` or `annuncio`), title, content, group (FAQ only), publishAt/expireAt (announcements only). Ticket reply: message; ticket status: status. Both require a JSON string and reject unknown keys (BE-93B); the existing text length and allowed status checks remain. The existing services still enforce the kind-specific allowlists, required fields, ranges, catalog invariants and permission hierarchy. For dedicated map-based mutations the DTO readers retain supplied-key presence: missing fields are not changed, explicit null retains the existing clearing semantics where permitted. JSON integers and previously accepted integer strings are accepted; fractional amounts, invalid types, unknown mutation keys and string booleans are rejected. Parsing may reject malformed requests before service authorization, but no additional valid operation or access is granted. Null ticket reply now returns 400 instead of saving the text `null`.

## BE-93 group B safeguards

The existing roles, game invariants, database schema and dedicated operations are preserved. BE-93B closes a request validation gap: ticket reply and status DTOs use strict delegating readers, so numeric/boolean/array/object values cannot be coerced into text and unrelated fields cannot be silently ignored. Malformed requests return 400; valid request/response field names and ticket workflow are unchanged. Service authorization and CSRF remain mandatory.

Staff awaiting initial setup cannot access administrative reads, exports or writes. The current account and credential stamp are checked on each request; a role change revokes old sessions. OWNER and ADMIN may change the role/state or erase strictly lower-ranked accounts under the existing restrictions; DEVELOPER cannot perform these restricted operations. Credits and gifts follow the existing lower-rank or authorized self-benefit policy; gifts require an active recipient and active BASE pack. The `__canManage` flag is a display hint, not a guarantee of permission for every dedicated operation. All exposed generic archive tables are read-only: POST, PUT and DELETE are forbidden even to OWNER, including hidden game tables. Metadata never permits a bypass of the dedicated checks. Rejected mutations do not alter domain data or add successful audit events.

Ticket reads retain the existing staff-wide visibility; reply and status mutation check the ticket owner's role (equal or lower rank, or no linked user). The server determines reply author; client-supplied author/user IDs are rejected. Archive reads retain their existing allowlist and filters. User and credit-transaction CSV exports are intentionally stricter than on-screen reads: only the operator's own records or strictly lower-ranked users' records are included. User CSV excludes email, password and other private fields. Resource/statistics CSV exports use UTF-8, no-store, the existing columns, filter validation, and an EXPORT audit entry on success; audit CSV reads the filtered audit history without recursively adding an EXPORT event. Existing audit date boundaries and 10,000-row archive/audit export limits are unchanged. No new access rights, frontend or database migration are introduced.

`BackofficeSafetyHttpPostgresTest` adds ten HTTP scenarios for setup and revocation, all staff roles and generic-write denial, dedicated hierarchy and self-benefits, strict ticket validation and unchanged state/audit on rejection, CSV scope, dashboard dates and audit filtering, and generated OpenAPI. The existing BE-84B, BE-91B, account erasure, management, catalog and permission tests remain enabled.

## Errors and Swagger

Group A's ApiProblem remains the error shape for handled API exceptions: type, title, status, detail (Italian). Group B also localizes HTTP 405/406/415 and preserves protocol headers such as `Allow` and `Accept`. These do not replace the default framework fallback for unrelated unhandled failures. `204` has no body. OpenAPI `/v3/api-docs` documents typed administrative DTOs, error media types, dynamic archive metadata and forbidden generic writes. Swagger UI `/swagger-ui.html`. Run the full PostgreSQL regression and JavaDoc before integrating. See [API_CONTRACTS.md](API_CONTRACTS.md) and [TESTING.md](TESTING.md).
