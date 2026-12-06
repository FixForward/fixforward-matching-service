# R3 Cross-service contracts (v1)

This document is the versioned implementation contract for J2.4, J2.7 and J2.9. No service may query another service's database.

## 1. Repair Request -> Matching

### Trigger
Keep the existing RabbitMQ event unchanged for compatibility:
- Exchange: `fixforward.events` (topic)
- Routing key: `repair-request.ready-for-matching.v1`
- Event type: `RepairRequestReadyForMatching`
- Schema version: `1`
- Required fields: `eventId`, `eventType`, `schemaVersion`, `occurredAt`, `repairRequestId`, `assessmentId`

The event is a notification, not the source of matching facts. The consumer must retrieve the current request state before matching.

### Authoritative read endpoint
`GET /internal/v1/repair-requests/{repairRequestId}/matching-snapshot`

OAuth2 resource-server JWT required; caller must have scope `matching.read`. Return 404 if absent, 409 if not READY_FOR_MATCHING, and never return a snapshot for PENDING, RETRYING or FAILED requests.

Response:
```json
{
  "repairRequestId":"uuid",
  "status":"READY_FOR_MATCHING",
  "assessmentId":"uuid",
  "productId":"uuid",
  "productCategoryId":"uuid",
  "faultCategory":"string",
  "requiredSkills":["string"],
  "serviceLocation":{"city":"string","state":"string","postalCode":"string","country":"IN"},
  "snapshotVersion":1
}
```
The Repair Request service owns request status, fault category, required skills and the service location captured for this request. Product Service remains authoritative for product category; Repair Request must resolve and snapshot it before returning this endpoint. Do not infer customer location from provider address.

## 2. Matching -> Provider

### Authoritative read endpoint
`GET /internal/v1/matching/providers?productCategoryId={uuid}&city={city}&state={state}&postalCode={postalCode}&availableAt={ISO-8601}`

OAuth2 resource-server JWT required; caller must have scope `matching.read`. Provider Service's existing internal controller protects this path with `SCOPE_matching.read`. Matching uses the provider-owned endpoint; it does not query Provider Service tables.

Response contains provider identity and verification, supported categories, service areas, technician skills/expertise and availability, plus optional feedback. Provider Service owns all values. Feedback currently returns null when no authoritative feedback source is configured; ranking treats it as unavailable. The provider response may also contain a technician timezone, which Matching ignores because availability is already evaluated by Provider Service for the requested instant.

## 3. Service identity and transport security

- OAuth2 client-credentials flow; no end-user JWT forwarding and no static shared token.
- Matching Service client registration uses environment-supplied client ID/secret and configured token URI; both Repair Request and Provider calls use scope `matching.read`.
- Both upstream resource servers validate JWT signature, issuer and expiry and require `SCOPE_matching.read`.
- TLS is mandatory outside local development.
- HTTP connect timeout: 2 seconds; response timeout: 5 seconds; no unbounded retries. Retry only transient 5xx/429/connection failures with a small bounded policy; never retry 4xx.
- Secrets are environment/secret-manager values only.

## 4. Matching evaluation and persistence

- The readiness event is checked against the authoritative snapshot's repair-request and assessment IDs.
- Matching asks Provider Service for candidates using the snapshot's product category, city, state, postal code and current evaluation instant.
- The deterministic `MatchingEngine` applies active/verified provider checks, supported category, active service area, technician active/available status, all required skills, skill expertise, experience, exact-postal preference and optional feedback tie-breakers.
- Outcome is `MATCHED` when one or more eligible technicians exist, otherwise `NO_ELIGIBLE_PROVIDERS`.
- One logical row per repair request is maintained in `matching_results`; later assessment events update the same row. The event inbox stores the validated request snapshot and final evaluation outcome.
- Event inbox status `MATCHED` or `NO_ELIGIBLE_PROVIDERS` means matching evaluation completed; it does not mean a customer has accepted a provider.

## 5. Matching API and versioning

The matching result retrieval APIs are a separate API-surface task. Breaking payload changes require a new event schema version/routing key and a new internal API version. Unknown event schema versions are rejected and dead-lettered.

## 6. Readiness consumer and durable inbox

- Matching consumes `RepairRequestReadyForMatching` from the existing `fixforward.events` topic exchange using routing key `repair-request.ready-for-matching.v1`.
- Queue: `matching.repair-request-ready.v1`; dead-letter exchange: `fixforward.events.dlx`; dead-letter queue: `matching.repair-request-ready.dlq`; dead-letter routing key: `matching.repair-request-ready.dead`.
- The consumer validates the envelope, fetches the authoritative Repair Request snapshot, calls Provider Service, evaluates candidates and persists the result plus event inbox entry in the same database transaction.
- Duplicate event IDs are acknowledged without repeating upstream reads or evaluation. Later event IDs for a new assessment update the existing logical result for that repair request.
- Only transient upstream 5xx/429/connection failures are retried, with bounded attempts. Non-retryable contract/state 4xx and invalid messages are dead-lettered.
