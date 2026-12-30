# flight-api — Flight Data Management API

REST API for managing and searching flight data (challenge step 1 + step 2):

- **Step 1** — CRUD over own flight records held in an in-memory H2 database.
- **Step 2** — searches with both `origin` and `destination` additionally query the
  external **CrazySupplier** API and merge its offers into the response
  (fail-open: if the supplier is unavailable, own results are returned unchanged).

Built spec-first: the requirements, contract and design decisions live in
[`docs/spec/`](docs/spec/README.md) and are enforced by tests.

## Tech stack

- Java 25 (LTS), Spring Boot 4.2.1, Maven (wrapper included)
- Spring Web, Spring Data JPA, in-memory H2 (`create-drop`)
- springdoc-openapi 3.2.1 (Swagger UI + `/v3/api-docs`)
- WireMock 3.13.3 (offline supplier stubs), JUnit 5, AssertJ, Mockito

## Build & run

```bash
./mvnw verify          # compile + all 56 tests (offline; WireMock only)
./mvnw spring-boot:run # start on http://localhost:8080
```

Interactive docs: <http://localhost:8080/swagger-ui/index.html>
OpenAPI JSON: <http://localhost:8080/v3/api-docs>

## Endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| `GET` | `/api/v1/flights` | Search/filter: `origin`, `destination`, `airline`, `departureFrom/To`, `arrivalFrom/To` (AND semantics) |
| `POST` | `/api/v1/flights` | Create a flight (`201` + `Location`) |
| `GET` | `/api/v1/flights/{id}` | Read one flight |
| `PUT` | `/api/v1/flights/{id}` | Full replacement |
| `DELETE` | `/api/v1/flights/{id}` | Delete (`204`) |

Errors are RFC 9457 `application/problem+json` (`400` validation, `404` unknown id).
Airport codes are 3 letters, normalised to upper case; date-times are ISO-8601
(a missing offset is read as UTC). Supplier offers are merged with `id: null`
and never persisted.

The full request/response contract is [`docs/spec/openapi.yaml`](docs/spec/openapi.yaml);
`OpenApiContractTest` asserts the live docs cover it operation for operation.

## Configuration

| Property | Default | Meaning |
| --- | --- | --- |
| `crazy-supplier.enabled` | `true` | Master switch for the external supplier (FR-107) |
| `crazy-supplier.base-url` | `https://api.crazy-supplier.com` | Supplier base URL |
| `crazy-supplier.connect-timeout` | `2s` | TCP connect budget |
| `crazy-supplier.read-timeout` | `3s` | Response read budget (FR-108) |
| `app.seed.enabled` | `false` | Insert demo flights at startup (A-018) |
| `server.port` | `8080` | HTTP port |

Tests run fully offline: `src/test/resources/application.yml` disables the
supplier, and `CrazySupplierSearchIntegrationTest` points it at a local WireMock
stub instead.

## Documentation

- [Requirements + traceability matrix](docs/spec/README.md) — FR-xxx → test names
- [Assumptions](docs/spec/assumptions.md) — A-001 … A-019 (incl. why HTTP/1.1 and the Jetty BOM override)
- [Design](docs/spec/design.md) — components and search flow (§9: planned v2 design)
- [Roadmap](docs/spec/roadmap.md) — planned (v2) work as separate tasks T-1…T-4
- [ADRs](docs/spec/adr/) — 001 in-memory H2, 002 CrazySupplier client, 003 contract-first OpenAPI, 004–007 planned v2 work (Proposed)

## Roadmap — planned (v2)

Not implemented yet (assumptions A-011/A-012/A-015/A-016). Each item is its
**own implementation task** with acceptance criteria, contract deltas, config,
tests and pitfalls in [`docs/spec/roadmap.md`](docs/spec/roadmap.md):

| Task | Initiative | Draft IDs | Decision |
|---|---|---|---|
| T-1 | Authentication + rate limiting | NFR-008, NFR-009 | [ADR-005](docs/spec/adr/ADR-005-authentication-rate-limiting.md) |
| T-2 | Supplier retries + circuit breaker | FR-110, FR-111 | [ADR-006](docs/spec/adr/ADR-006-supplier-resilience.md) |
| T-3 | De-duplication (supplier vs own) | FR-112 | [ADR-007](docs/spec/adr/ADR-007-deduplication.md) |
| T-4 | Pagination (envelope response — breaking → contract v3.0.0) | FR-010 | [ADR-004](docs/spec/adr/ADR-004-pagination.md) |

Implemented behaviour is unchanged: `openapi.yaml` and the test suite (56
tests) still describe v1 only.
