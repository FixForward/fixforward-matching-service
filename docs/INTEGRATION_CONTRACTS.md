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


## 6. Matching Service snapshot client implementation

The Matching Service uses `HttpRepairRequestMatchingSnapshotClient` to call the endpoint above. The readiness event is only a trigger; the returned snapshot is the source of truth.

Configuration is supplied through environment variables:

| Variable | Purpose |
|---|---|
| `REPAIR_REQUEST_SERVICE_URL` | Repair Request Service base URL |
| `MATCHING_OAUTH2_REGISTRATION_ID` | Spring OAuth2 client registration (default `matching-service`) |
| `MATCHING_OAUTH2_CLIENT_ID` | Service client ID |
| `MATCHING_OAUTH2_CLIENT_SECRET` | Service client secret |
| `OAUTH2_TOKEN_URI` | Approved OAuth2 token endpoint |

The registration requests the `matching.read` scope using the OAuth2 client-credentials grant. No end-user JWT is forwarded and no token or secret is stored in source control.

The client validates the returned repair-request ID, `READY_FOR_MATCHING` state, required identifiers, category, fault category, required skills, service location and snapshot version before returning the snapshot to orchestration.

Error handling:
- 404 and 409 are retained as non-retryable upstream state/contract responses.
- 429 and 5xx responses are classified as retryable.
- Connection failures and unreadable upstream responses are represented as retryable 503 failures.
- A mismatched repair-request ID or invalid/incomplete snapshot is rejected as a 502/409 contract failure.

This implements the authenticated HTTP client slice of R3.4. RabbitMQ event consumption, event inbox/idempotency, orchestration and end-to-end authentication remain separate R3.4 work and are not claimed complete by this change.
