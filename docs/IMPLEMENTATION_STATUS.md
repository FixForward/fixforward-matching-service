# R3 implementation and acceptance status

Last reviewed against `main` commit `0e8caf2483488dbde8ccbbf67c44c473625159d4` and CI run #173 on 11 December 2026.

## Implementation tracker

| Task | Status | Evidence / qualification |
|---|---|---|
| R3.1 Spring Boot / Java 21 project | Implemented | Application bootstrap and Maven build |
| R3.2 PostgreSQL and Flyway | Implemented | Migrations V1-V4; PostgreSQL Testcontainers migration/concurrency tests |
| R3.3 Matching result entities | Implemented | Matching result and event inbox entities/repositories |
| R3.4 Repair Request integration | Implemented in code; live acceptance open | Versioned readiness event, authenticated authoritative snapshot, request/assessment ID validation, owner persisted from snapshot; live Identity/Repair Request/Provider workflow remains outstanding |
| R3.5 Provider Service integration | Implemented in code; live acceptance open | Provider matching client and Provider internal candidate endpoint; real authenticated upstream call remains outstanding |
| R3.6 Product category matching | Implemented and unit tested | Exact UUID match; missing/mismatched category fails closed |
| R3.7 Skill matching | Implemented and unit tested | Trimmed, case-insensitive exact required-skill matching |
| R3.8 Geographical service area checks | Implemented and unit tested | Active area, city/state and optional postal-code matching |
| R3.9 Availability checks | Implemented and approved for matching-time semantics | Provider evaluates `availableAt`; the approved v1 contract treats availability as availability at matching evaluation time because the snapshot has no appointment slot |
| R3.10 Verification checks | Implemented and unit tested | Provider must be active and exactly VERIFIED |
| R3.11 Deterministic ranking | Implemented, unit tested and approved | Expertise, experience, exact postal match, optional feedback, review count and stable UUID tie-breakers; missing feedback is treated as unavailable because no authoritative endpoint exists |
| R3.12 Matching result APIs | Implemented | Customer ownership-scoped result API and internal quotation eligibility API |
| R3.13 No eligible provider handling | Implemented and integration tested | Persists `NO_ELIGIBLE_PROVIDERS` with empty candidate list |
| R3.14 Unit and integration tests | Verified on main | CI #173: 47 tests, 0 failures, 0 errors, 0 skipped |
| R3.15 Docker and GitHub Actions | Dockerfile and Testcontainers verified on main; compose stack and image runtime CI enhancement added in PR #21, awaiting execution | Testcontainers created real PostgreSQL 16 and RabbitMQ containers; PR #21 adds image build and application-container smoke |
| R3.16 README and API documentation | Implemented | README, integration contracts and ranking rules |
| R3.17 Pull request and review | Pending for final Docker CI increment | PR #21 is Draft; Raja22185 requested as reviewer |

## Verified CI evidence

Main workflow: [Matching CI run #173](https://github.com/FixForward/fixforward-matching-service/actions/runs/48469296890)

- Maven `verify` completed successfully.
- 47 tests passed; no failures, errors or skipped tests.
- The Testcontainers suite started PostgreSQL 16 and RabbitMQ 4 containers.
- Flyway validated and applied all four migrations.
- The RabbitMQ integration tests covered `MATCHED`, `NO_ELIGIBLE_PROVIDERS`, retry after transient upstream errors, duplicate event idempotency and dead-lettering of unsupported event versions.
- PostgreSQL concurrency tests verified one inbox marker for concurrent duplicate events and one matching result row for concurrent upserts.
- The positive and negative event tests mock the upstream Repair Request and Provider HTTP clients. They are not live cross-service OAuth2 evidence.

## Docker runtime verification

The existing Dockerfile builds a Java 21 runtime image and runs as a non-root user. Main CI #173 created PostgreSQL and RabbitMQ containers successfully with Testcontainers. PR #21 adds `compose.yaml` and `.env.example` for a local Matching + PostgreSQL + RabbitMQ stack.

[PR #21](https://github.com/FixForward/fixforward-matching-service/pull/21) adds an additional CI stage to:
1. Build the Matching Service Docker image.
2. Create an isolated Docker network.
3. Start PostgreSQL and RabbitMQ containers and wait for health.
4. Start the Matching Service image against those dependencies.
5. Wait for Actuator health and assert that customer and internal machine endpoints reject anonymous requests.
6. Collect logs and clean up containers/network.

This new image-build/container-runtime stage is not verified until PR #21's latest workflow reports success. A preflight now attempts to start Docker Desktop or use Podman, and fails before Maven if no container engine is available. A separate manual `Matching Live R3 Acceptance` workflow has been added to run the OAuth2 smoke script against real services for both matching outcomes; it has not yet been dispatched because live service URLs, request fixtures and short-lived owner JWTs must be configured.

## Remaining acceptance blockers

1. **Live cross-service OAuth2/E2E:** run the smoke test against real Identity, Repair Request, Provider and Matching services using the configured matching.read client credentials and valid customer JWTs. Verify both `MATCHED` and `NO_ELIGIBLE_PROVIDERS` from ready repair requests.
2. **R3.9 appointment semantics:** the current Repair Request matching snapshot has no requested appointment instant or duration. Matching currently checks provider availability at the evaluation instant. The team must explicitly accept this interpretation or version the Repair Request contract to carry the requested booking slot and duration.
3. **R3.11 ranking policy:** deterministic precedence is implemented and documented. Customer feedback is optional because no authoritative feedback/rating source is exposed in the current contract. The team/product owner must approve the precedence and missing-feedback behavior.
4. **Final PR review:** PR #21 must pass its new Docker runtime workflow and receive independent approval before merge.

## Related merged PRs

- Matching #9: matching foundation and contracts.
- Matching #10 and #11: Repair Request snapshot integration and matching APIs.
- Matching #13: real RabbitMQ/PostgreSQL no-provider Testcontainers workflow.
- Matching #16: OAuth2 runtime smoke script.
- Matching #17: positive MATCHED persistence test and acceptance-script support.
- Matching #19: machine-authenticated provider eligibility API.
- Matching #20: duplicate JwtDecoder import fix.
- Provider #8 and #12: internal provider matching API and RS256/HS256 resource-server support.
- Repair Request #21, #23, #24, #25 and #29: readiness event, matching snapshot, owner field and RS256/HS256 resource-server support.

Do not mark R3 100% complete until the live cross-service outcomes, availability semantics decision, ranking policy approval, and final PR review are evidenced.
