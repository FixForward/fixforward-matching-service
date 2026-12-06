# FixForward Matching Service

Spring Boot 4 / Java 21 service responsible for provider and technician eligibility, deterministic ranking, persisted matching outcomes and no-eligible-provider handling.

## Responsibilities
- Consume the Repair Request Service `RepairRequestReadyForMatching` v1 event.
- Confirm request readiness and retrieve the authoritative matching snapshot from Repair Request Service.
- Retrieve provider/technician eligibility data from Provider Service through its matching read API.
- Apply deterministic backend eligibility and ranking rules (never AI-generated qualifications or availability).
- Persist one outcome per repair request; repeated readiness events are idempotent.
- Expose authenticated matching result APIs.

## Local configuration
Set `MATCHING_DB_URL`, `MATCHING_DB_USERNAME`, `MATCHING_DB_PASSWORD`, `RABBITMQ_HOST`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `REPAIR_REQUEST_SERVICE_URL`, `PROVIDER_SERVICE_URL`, `OAUTH2_ISSUER_URI` and the OAuth2 client credentials described in `docs/INTEGRATION_CONTRACTS.md`. Never commit credentials.

## Contracts and rules
- [Cross-service contracts](docs/INTEGRATION_CONTRACTS.md)
- [Eligibility and deterministic ranking](docs/RANKING.md)

## Build
`./mvnw test`
