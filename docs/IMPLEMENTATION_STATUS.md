# R3 implementation status

This branch currently contains:
- Java 21 / Spring Boot 4 application bootstrap.
- PostgreSQL/Flyway matching result table and repository.
- Deterministic eligibility/ranking engine and unit tests.
- Dockerfile and Java 21 GitHub Actions workflow.
- Cross-service contract and ranking documentation.

Not yet complete:
- RabbitMQ listener, event inbox and duplicate-event handling.
- OAuth2 client-credentials token acquisition and JWT resource-server configuration.
- Repair Request and Provider HTTP clients and their upstream endpoint implementations.
- Matching orchestration, result write/update service and read APIs.
- Testcontainers integration and cross-service contract tests.

Do not merge until the above are implemented and CI is green. The upstream service contract branches are documentation-only drafts at this point.
