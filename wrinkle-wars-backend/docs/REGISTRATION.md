# Registration contract (BE-94)

Obtain the session CSRF token from `GET /api/auth/csrf` and submit it as `X-CSRF-TOKEN` with the session cookie.

```json
{"email":"player@example.org","displayName":"Player","name":"Mario","surname":"Rossi","password":"ExamplePassword123"}
```

`POST /api/auth/register` validates email, nickname and password, stores a BCrypt hash and allocates 15 distinct elders, Starter del Tramonto and three unopened MEMORIES packs in the registration transaction. Name and surname are optional. Successful registration binds the session; existing login, staff onboarding, CSRF, cookie and account-erasure behavior is unchanged.

`privacyRead`, `dataProcessingAccepted` and `policyVersion` are no longer part of `RegistrationRequest`. `GET /api/auth/policy-version` is removed. Existing `privacy_acceptances` records and the entity/repository remain for historical access and account erasure. No schema change or production database operation is required.

Three registration FAQs are updated in the 228-row seed. On older databases, a separate one-time marker records the content update. Only rows with the exact previous title, content and group and unchanged timestamps/publication metadata are updated. Missing rows are not recreated; edited rows are logged by slug for staff review. The previous seed marker remains untouched. Run and validate this upgrade only on disposable databases before any separately authorized deployment.

The frontend is outside BE-94's modification scope. Its field mapping remains `firstName` to `name`, `lastName` to `surname`, and `nickname` to `displayName`. The UI must later remove its mandatory acknowledgement form. The OpenAPI schema is generated from the five-field record.

The rulebook, marketing, trade behavior and production database are outside this change. See `TESTING.md` for the regression requirements.

## Account validation (BE-96)

Email is limited to 254 characters; optional name and surname are limited to 80 each. Existing nickname constraints are unchanged. Registration, password changes and password recovery require at least eight characters and at most 72 UTF-8 bytes. Initial staff activation requires at least twelve characters with uppercase, lowercase and digit, and the same byte limit. Invalid input returns HTTP 400 without allocating starter resources. Profile and staff email updates also enforce the persisted email limit. No schema change is required.
