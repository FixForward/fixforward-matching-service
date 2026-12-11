# R3 Cross-service contracts (v1)

This document is the versioned implementation contract for J2.4, J2.7 and J2.9. No service may query another service's database.

## 1. Repair Request -> Matching
The existing RabbitMQ event remains unchanged:
- Exchange: `fixforward.events` (topic)
- Routing key: `repair-request.ready-for-matching.v1`
- Event type: `RepairRequestReadyForMatching`
- Schema version: `1`
- Required fields: `eventId`, `eventType`, `schemaVersion`, `occurredAt`, `repairRequestId`, `assessmentId`

The event is a trigger only. Matching retrieves `GET /internal/v1/repair-requests/{repairRequestId}/matching-snapshot` using OAuth2 scope `matching.read`. The endpoint returns 404 if absent and 409 if not READY_FOR_MATCHING. Its response supplies `customerId` (the persisted owner), product category, required skills and the captured service location. Matching persists that owner alongside the result; it never accepts an owner ID from a customer request.

## 2. Customer -> Matching result retrieval
`GET /api/v1/matching/repair-requests/{repairRequestId}` requires a verified Identity Service JWT with `ROLE_CUSTOMER` and a UUID `userId` claim. Matching validates the HS256 signature using the same Base64-encoded `JWT_SECRET` as Identity Service. It queries by both `repair_request_id` and `customer_id`; missing results and results owned by another customer both return 404 to avoid disclosing another customer's repair request. The result response contains the outcome, ranking version, evaluation timestamp and parsed result payload, but not internal event inbox data.

The owner is sourced only from `customerId` in the authenticated internal Repair Request snapshot. Customer JWTs are not forwarded to upstream service-to-service calls; the existing OAuth2 client-credentials flow remains separate.

## 3. Matching -> Provider
Matching calls the Provider Service's existing endpoint:
`GET /internal/v1/matching/providers?productCategoryId={uuid}&city={city}&state={state}&postalCode={postalCode}&availableAt={ISO-8601}`

The endpoint is protected by `SCOPE_matching.read`. Provider Service remains authoritative for provider verification, category support, service areas, technician skills and availability. Matching never reads Provider Service tables. Feedback is nullable and is treated as unavailable when no authoritative source exists.

## 4. Service identity and retries
- OAuth2 client credentials; no customer JWT forwarding or static shared token.
- Matching uses environment-supplied client ID/secret and token URI, requesting `matching.read` for both upstream APIs.
- Both Provider Service and Repair Request Service validate Identity-issued RS256 JWTs using the Identity JWKS endpoint. Each resource server validates the configured issuer, the `fixforward-internal-services` audience, token validity/expiry, and the `matching.read` scope before allowing its internal matching endpoint. Customer HS256 JWTs are a separate authentication flow and are not accepted as machine credentials.
- TLS is required outside local development.
- Retry only transient 5xx, 429 and connection failures with bounded attempts. Never retry 4xx or invalid event envelopes.
- Secrets remain in environment/secret-manager configuration.

## 5. Matching evaluation and persistence
- The event's repair-request and assessment IDs must match the authoritative snapshot.
- Matching queries providers using product category, city, state, postal code and the current evaluation instant.
- The current Repair Request snapshot has no requested appointment instant or duration. Availability therefore means available at matching evaluation time; it does not prove fit for a customer-selected future booking slot. Add an authoritative slot to a versioned contract or record explicit agreement to this interpretation before closing R3.4/R3.9.
- The deterministic `MatchingEngine` filters active/verified providers, supported category, active service area, active and available technicians, and technicians holding every required skill.
- Ranking uses minimum matched-skill expertise, total years of experience, exact-postal match and optional feedback tie-breakers.
- Outcome is `MATCHED` or `NO_ELIGIBLE_PROVIDERS`.
- One logical row per repair request is maintained in `matching_results`, including the authoritative `customer_id` owner; a PostgreSQL `INSERT ... ON CONFLICT` upsert safely serializes concurrent first-result writes. Later assessment events update the same row.
- Network calls and evaluation complete before the persistence transaction starts. The inbox marker and matching result are committed in one short database transaction.

## 6. Event inbox and versioning
- Queue: `matching.repair-request-ready.v1`; exchange: `fixforward.events`; routing key: `repair-request.ready-for-matching.v1`.
- Dead-letter exchange: `fixforward.events.dlx`; dead-letter queue: `matching.repair-request-ready.dlq`; routing key: `matching.repair-request-ready.dead`.
- Inbox insertion uses PostgreSQL `ON CONFLICT DO NOTHING`; concurrent duplicate event IDs become a no-op and do not overwrite the result.
- Breaking event/API changes require a new schema version/routing key/API version. Unknown event versions are dead-lettered.

## 7. Runtime verification status and limitations

The implementation and local dependency tests are present on Matching main:
- RabbitMQ readiness event consumer, inbox deduplication, bounded retry and dead-letter queue.
- PostgreSQL persistence with migrations V1-V4 and concurrency-safe insert/upsert statements.
- Repair Request and Provider HTTP clients using Identity OAuth2 client credentials.
- Customer HS256 result API and RS256 machine-only quotation eligibility API.
- Deterministic category, skill, geography, availability, verification and ranking rules.

Matching CI run #173 passed 47 tests with zero failures, errors or skips. Its Testcontainers tests started PostgreSQL 16 and RabbitMQ 4, applied all four migrations, exercised MATCHED and NO_ELIGIBLE_PROVIDERS, transient upstream retry, duplicate event handling, unsupported-event dead-lettering, customer ownership and concurrent PostgreSQL writes. The integration tests mock the upstream HTTP client interfaces; they do not prove live OAuth2 token issuance or live HTTP calls to Identity, Repair Request and Provider.

Provider PR #12 (RS256 service-token / HS256 customer-token resource server) and Repair Request PR #29 (same dual-token validation) are now merged. The earlier statement that these PRs remained unmerged is obsolete. Identity's OAuth2 issuer and JWKS endpoint are also present on main.

The current self-hosted runner has successfully started Testcontainers dependencies. Matching PR #21 adds a Docker image build and full Matching application-container smoke against PostgreSQL and RabbitMQ; its new Docker image/runtime stage must pass before that increment is considered verified.

Remaining acceptance:
- Run the OAuth2 smoke script against live Identity, Repair Request and Provider endpoints with the matching.read client credentials.
- Verify both MATCHED and NO_ELIGIBLE_PROVIDERS through the live RabbitMQ event-to-result flow and owner customer API using real ready repair requests and valid customer JWTs.
- Resolve R3.9 slot semantics. The current authoritative Repair Request snapshot has no requested appointment instant or duration, so Matching passes its evaluation instant as Provider's availableAt. This verifies availability at matching time, not fit for a customer-selected future booking slot. The team must explicitly accept this meaning or version the contract to carry the requested slot and duration.
- Obtain approval of the deterministic ranking precedence and missing-feedback behavior. No authoritative customer-feedback source is currently exposed; feedback remains optional and is not fabricated.

Do not treat Testcontainers tests with mocked upstream HTTP clients, a smoke script that skips customer-result assertions, or a green Maven run as complete live cross-service E2E evidence.

## 8. Reproducible live acceptance

Run the commands in the Matching Service README's [Live R3 acceptance](../README.md#live-r3-acceptance) section against Identity, Repair Request, Provider, Matching, PostgreSQL and RabbitMQ. The test data must include two repair requests that have already passed AI assessment and emitted readiness events: one with an eligible provider/technician and one without. Use an HS256 customer token belonging to each request owner when checking the customer result API. The script verifies token issuance and claims, authenticated snapshot/candidate reads, invalid credential/token rejection, and (when configured) the persisted `MATCHED` or `NO_ELIGIBLE_PROVIDERS` response.

On the 7 December 2026 main branches, Identity's OAuth2 client-credentials issuer and Matching's two OAuth2 clients are present. Provider PR [#12](https://github.com/FixForward/fixforward-provider-service/pull/12) and Repair Request PR [#29](https://github.com/FixForward/fixforward-repair-request-service/pull/29) contain the pending dual RS256 service-token / HS256 customer-token resource-server changes. They remain unmerged pending the joint review and live acceptance requirements. Until those changes are approved and merged, successful authenticated upstream calls from Matching are not established.


## 9. Quotation submission authorization

Quotation Service must not trust a provider UUID or customer UUID supplied in a quotation request. It derives the provider UUID from the authenticated provider JWT and retrieves the repair-request owner from the authoritative Repair Request snapshot.

Before accepting a quotation, Quotation Service obtains an Identity-issued RS256 client-credentials token for its dedicated service identity with the `matching.read` scope. It performs both checks:

1. `GET /internal/v1/repair-requests/{repairRequestId}/matching-snapshot` at Repair Request Service. The request must be `READY_FOR_MATCHING`; the response's persisted `customerId` becomes the quotation owner.
2. `GET /internal/v1/matching/repair-requests/{repairRequestId}/providers/{providerId}` at Matching Service. Matching returns HTTP 200 only when the provider UUID occurs in the persisted deterministic candidate set for that repair request and the result outcome is `MATCHED`. Missing results, `NO_ELIGIBLE_PROVIDERS`, and providers not present in the candidate set return 404.

The new internal provider-eligibility endpoint is restricted to the RS256 `matching.read` machine scope and validates the Identity JWKS signature, issuer, audience `fixforward-internal-services`, and token expiry. Customer HS256 tokens cannot access this endpoint. Quotation Service fails closed if either upstream call or the Identity token exchange fails; no quotation is persisted.

Customer quotation reads and acceptance are separately scoped by the customer UUID from the verified JWT. Provider quotation reads and cancellation are scoped by the provider UUID from the verified JWT. A missing quotation and a quotation owned by another identity both return 404.
