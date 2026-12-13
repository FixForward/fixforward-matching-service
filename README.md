# FixForward Matching Service

Spring Boot 4 / Java 21 service responsible for provider and technician eligibility, deterministic ranking, persisted matching outcomes and no-eligible-provider handling.

## Responsibilities
- Consume the Repair Request Service `RepairRequestReadyForMatching` v1 event.
- Confirm request readiness and retrieve the authoritative matching snapshot from Repair Request Service.
- Retrieve provider/technician eligibility data from Provider Service through its matching read API.
- Apply deterministic backend eligibility and ranking rules (never AI-generated qualifications or availability).
- Persist one outcome per repair request; repeated readiness events are idempotent.
- Expose customer-authenticated matching result retrieval, scoped to the verified JWT `userId` and the owner ID supplied by Repair Request Service.

## Local configuration
Set `MATCHING_DB_URL`, `MATCHING_DB_USERNAME`, `MATCHING_DB_PASSWORD`, `RABBITMQ_HOST`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `REPAIR_REQUEST_SERVICE_URL`, `PROVIDER_SERVICE_URL`, `OAUTH2_TOKEN_URI`, `MATCHING_OAUTH2_CLIENT_ID`, `MATCHING_OAUTH2_CLIENT_SECRET`, `JWT_SECRET` (the same Base64-encoded HS256 secret used by Identity Service), and the OAuth2 client credentials described in `docs/INTEGRATION_CONTRACTS.md`. Never commit credentials.

## Customer matching results

`GET /api/v1/matching/repair-requests/{repairRequestId}` returns the latest persisted outcome only when the verified customer JWT `userId` matches the `customer_id` captured from the authoritative Repair Request matching snapshot. A missing result and a result owned by another customer both return `404 MATCHING_RESULT_NOT_FOUND`. Historical result rows created before the owner migration have a null owner and are intentionally not exposed.

The customer API validates HS256 signatures with `JWT_SECRET` and requires the `ROLE_CUSTOMER` role. This inbound customer authentication is separate from the Matching Service's OAuth2 client-credentials identity used for upstream service calls.

## Contracts and rules
- [Cross-service contracts](docs/INTEGRATION_CONTRACTS.md)
- [Eligibility and deterministic ranking](docs/RANKING.md)

## Service-to-service configuration

The Repair Request snapshot client and Provider Service matching client use the same OAuth2 client-credentials registration. Configure these environment variables before enabling cross-service calls:

- `REPAIR_REQUEST_SERVICE_URL`
- `MATCHING_OAUTH2_CLIENT_ID`
- `MATCHING_OAUTH2_CLIENT_SECRET`
- `OAUTH2_TOKEN_URI`
- Optional `MATCHING_OAUTH2_REGISTRATION_ID` (defaults to `matching-service`)

The token endpoint is the Identity Service OAuth2 Authorization Server (`POST /oauth2/token`); override `OAUTH2_TOKEN_URI` for the deployed Identity URL. The client uses `client_secret_basic`, the `client_credentials` grant and the least-privilege `matching.read` scope. Identity signs these machine tokens with RS256 and publishes public keys at `/oauth2/jwks`; tokens carry the configured issuer and `fixforward-internal-services` audience and expire after five minutes. Do not substitute a customer JWT or commit credentials. The inbound customer result API continues to use customer JWT authentication independently.

## Live R3 acceptance

The OAuth2 smoke test calls Identity, Repair Request and Provider. To also prove the complete Matching result path, provide the owner customer's existing HS256 token and the expected outcome. Use a repair request that has already completed its AI assessment and reached `READY_FOR_MATCHING`; its readiness event must be published to RabbitMQ.

```powershell
$env:OAUTH2_TEST_CUSTOMER_JWT = '<customer token for this repair request owner>'
$env:OAUTH2_TEST_EXPECTED_OUTCOME = 'MATCHED'
.\scripts\oauth2-runtime-smoke-test.ps1 -RepairRequestId '<matched repair request UUID>'

$env:OAUTH2_TEST_EXPECTED_OUTCOME = 'NO_ELIGIBLE_PROVIDERS'
.\scripts\oauth2-runtime-smoke-test.ps1 -RepairRequestId '<no-match repair request UUID>'
```

The test polls Matching's customer result API for up to 30 seconds, verifies the expected persisted outcome, and relies on Matching to enforce customer ownership. Repeat with a different ready request for each outcome. If either environment variable is omitted, the script performs the service-authentication checks but prints that the Matching outcome assertion was skipped; that run is not end-to-end matching evidence.

The version 2 readiness snapshot carries the customer's requested appointment start and end as ISO-8601 instants. Matching forwards that complete interval to Provider Service; a technician is eligible only when one configured availability interval contains the whole appointment window in the technician's local time zone. Matching fails closed for missing or invalid windows. Cross-midnight availability windows are not supported and are treated as unavailable.

## Build
`mvn -B verify`

## Local Docker Compose stack

The repository includes `compose.yaml` for the Matching Service plus its own PostgreSQL 16 and RabbitMQ containers. This creates the service's local runtime dependencies; Identity, Repair Request and Provider remain separate services and are not bundled.

1. Copy `.env.example` to `.env`.
2. Replace the placeholder database, RabbitMQ, JWT and OAuth2 values with local credentials. The OAuth2 client must be provisioned in Identity with `matching.read`.
3. Ensure Docker Desktop is running in Linux-container mode, or use another Docker-compatible engine.
4. Build and start the containers:

```bash
docker compose up --build -d
docker compose ps
docker compose logs -f matching-service
```

5. Check `http://localhost:8080/actuator/health`. The service applies Flyway migrations to the dedicated Matching database at startup.
6. Stop the local stack with `docker compose down`. Add `-v` only when intentionally deleting the local PostgreSQL and RabbitMQ data volumes.

The compose file exposes PostgreSQL on host port 5433 and RabbitMQ on 5673 (management UI 15673) to avoid colliding with the default service ports. The Matching API listens on 8080. The example environment file is a template only; do not commit a populated `.env`.

## Live cross-service R3 acceptance workflow

The manual GitHub Actions workflow `.github/workflows/live-r3-acceptance.yml` exercises the real Identity → Repair Request → Provider → Matching calls and asserts both persisted matching outcomes. It requires two already-processed repair requests: one expected to be `MATCHED`, and one expected to be `NO_ELIGIBLE_PROVIDERS`. Each request must be in `READY_FOR_MATCHING`, and its readiness event must have been published.

Configure these repository Actions secrets before dispatch:
- `MATCHING_OAUTH2_CLIENT_ID`
- `MATCHING_OAUTH2_CLIENT_SECRET`
- `OAUTH2_ISSUER`
- `MATCHED_CUSTOMER_JWT` (valid customer JWT belonging to the matched request owner)
- `NO_MATCH_CUSTOMER_JWT` (valid customer JWT belonging to the no-provider request owner)

Optional Actions variables:
- `IDENTITY_BASE_URL` (default `http://localhost:8081`)
- `REPAIR_REQUEST_BASE_URL` (default `http://localhost:8082`)
- `PROVIDER_BASE_URL` (default `http://localhost:8083`)
- `MATCHING_BASE_URL` (default `http://localhost:8080`)
- `OAUTH2_AUDIENCE` (default `fixforward-internal-services`)

Dispatch **Matching Live R3 Acceptance** with both repair-request UUIDs, product-category UUID, city/state and optional postal code/availability instant. Customer JWTs are time-limited; set fresh owner tokens immediately before dispatch and rotate/remove the temporary secrets afterwards. A successful run verifies Identity token issuance and JWKS signature/claims, authenticated Repair Request snapshot and Provider candidate reads, rejection of invalid credentials/tokens, and both customer-owned Matching results. This live workflow must pass before claiming cross-service R3 E2E complete.


## Provider matching inbox (R9)

Authenticated provider accounts can retrieve only the ranked technician candidates that belong to their linked provider profile:

`GET /api/v1/provider/matching/repair-requests`

The endpoint is provider-role-only. It forwards the signed Identity bearer token to Provider Service `GET /api/providers/me`, which maps the authenticated account subject to the provider profile ID. It does not require or trust a browser-supplied provider ID. It returns one entry per matching technician candidate, containing the provider's candidate record, authorised repair-request details, product/model/brand/warranty snapshot, validated AI assessment and five-minute repair photo/video preview URLs. Other providers' candidates and customer identity/contact data are not returned. `NO_ELIGIBLE_PROVIDERS` outcomes do not appear in a provider inbox. The endpoint is read-only; quotation submission remains a separate Quotation Service operation. The API Gateway's existing `/api/v1/matching/**` route must also route `/api/v1/provider/matching/**` to Matching Service; see the Gateway R9 follow-up note.
The provider inbox resolves the provider profile by forwarding the signed Identity bearer token to Provider Service `GET /api/providers/me`; it does not depend on a `providerId` JWT claim (Identity tokens currently carry `userId` and `roles`). Provider Service must have RS256 Identity user-token validation enabled and the correct Identity JWKS URI, issuer and `fixforward-api` audience configured. The matching API accepts the production RS256 Identity user token as well as the legacy HS256 token path.

The provider inbox fetches the provider-safe repair snapshot from Repair Request Service, product/model/brand/warranty from Product Service, validated AI assessment from AI Service and short-lived S3 preview URLs from Document Service. These internal calls use the Matching Service machine credential with `matching.read`. The public provider response is assembled only after filtering persisted candidates to the provider ID resolved through Provider Service. Customer IDs/contact details, prompts, model-provider metadata and serial numbers are not returned. Document preview links expire after five minutes; `S3_PRESIGNED_ENDPOINT` must be reachable by provider browsers.
