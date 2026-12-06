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

OAuth2 resource-server JWT required; caller must have scope `matching.read`. This endpoint is read-only and must not be protected by provider-owner/admin roles. It is only for service identities.

Response is a stable array of provider snapshots:
```json
[{
  "providerId":"uuid",
  "providerName":"string",
  "active":true,
  "verificationStatus":"VERIFIED",
  "supportedProductCategoryIds":["uuid"],
  "serviceAreas":[{"city":"string","state":"string","postalCode":"string|null"}],
  "technicians":[{
    "technicianId":"uuid",
    "active":true,
    "skills":[{"name":"string","expertiseLevel":"BEGINNER|INTERMEDIATE|ADVANCED|EXPERT","yearsExperience":0}],
    "available":true,
    "availabilityCheckedAt":"ISO-8601"
  }],
  "feedback":{"averageRating":0.0,"reviewCount":0}
}]
```
Provider Service owns all fields in this response. A provider is never considered verified based on client-supplied data. If feedback has no authoritative source yet, return null (not a fabricated rating) and ranking must treat it as unavailable.

## 3. Service identity and transport security

- OAuth2 client-credentials flow; no end-user JWT forwarding and no static shared token.
- Matching Service client registration uses environment-supplied client ID/secret and the configured token URI.
- Both upstream resource servers validate JWT signature, issuer and expiry and require `SCOPE_matching.read`.
- TLS is mandatory outside local development.
- HTTP connect timeout: 2 seconds; response timeout: 5 seconds; no unbounded retries. Retry only transient 5xx/connection failures with a small bounded policy; never retry 4xx.
- Secrets are environment/secret-manager values only.

## 4. Matching API

- `GET /api/v1/matches/{repairRequestId}` returns the persisted result.
- `GET /api/v1/matches/{repairRequestId}/providers` returns ranked eligible providers.
- The API is authenticated; customers may read only their own repair request's results through propagated user authorization at the API boundary. Internal service access uses `matching.read`.
- Outcome enum: `MATCHED`, `NO_ELIGIBLE_PROVIDERS`, `RETRY_PENDING`, `FAILED`.
- One logical result per repair request. A unique database constraint on `repair_request_id` plus event inbox uniqueness on `event_id` provides idempotency. Reprocessing a later assessment version updates the same logical result with a new version.

## 5. Versioning

Breaking payload changes require a new event schema version/routing key and a new internal API version. Unknown schema versions are rejected and dead-lettered; they are not silently interpreted.

## 6. Snapshot client implementation

The Matching Service uses `HttpRepairRequestMatchingSnapshotClient` to call the endpoint above. The readiness event is only a trigger; authoritative facts are read from Repair Request Service. The client validates the request ID, `READY_FOR_MATCHING` state, required matching facts and snapshot version. It obtains a service access token through the configured OAuth2 client-credentials registration; credentials and token URI are environment-supplied.

## 7. Readiness consumer and durable inbox

- Matching consumes `RepairRequestReadyForMatching` from the existing `fixforward.events` topic exchange using routing key `repair-request.ready-for-matching.v1`.
- Queue: `matching.repair-request-ready.v1`; dead-letter exchange: `fixforward.events.dlx`; dead-letter queue: `matching.repair-request-ready.dlq`; dead-letter routing key: `matching.repair-request-ready.dead`.
- The consumer rejects null/invalid required envelope fields, wrong event types and unknown schema versions. The event is never treated as the source of matching facts.
- The handler checks `matching_event_inbox.event_id` before making the upstream call. It fetches the authoritative snapshot and persists the event plus snapshot JSON with status `SNAPSHOT_VALIDATED`. A repeated event ID is acknowledged without repeating the snapshot read.
- A transient upstream error is allowed to escape the listener and is retried a bounded number of times. After retry exhaustion, RabbitMQ dead-letters the message. Contract/state 4xx failures are not retried by the HTTP client; invalid messages are dead-lettered.
- This consumer slice stops after durable snapshot validation. Provider discovery, ranking, matching result persistence and API exposure remain separate orchestration work; the inbox status must not be interpreted as a completed match.

