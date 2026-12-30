# Specification — flight-api

Spec-driven development workspace for the *Flight Data Management Application*
challenge. **Specs are written first; code and tests follow and are traced back
to spec IDs.**

## Documents

| Document | Purpose |
|---|---|
| [`requirements.md`](requirements.md) | Functional (FR-xxx) & non-functional (NFR-xxx) requirements with acceptance criteria |
| [`openapi.yaml`](openapi.yaml) | **API contract** (OpenAPI 3.1) — source of truth for the API surface |
| [`design.md`](design.md) | Architecture, components, search flow, time zones, error model, config, test strategy (+ §9 planned v2 design) |
| [`assumptions.md`](assumptions.md) | A-001…A-019 — every open point of the challenge and how it was resolved |
| [`roadmap.md`](roadmap.md) | **Planned (v2) work** — tasks T-1…T-4: auth/rate-limiting, supplier resilience, de-duplication, pagination (draft IDs, contract deltas, pitfalls) |
| [`adr/`](adr/) | Decision records: ADR-001 (H2 in-memory), ADR-002 (CrazySupplier client), ADR-003 (contract-first OpenAPI), ADR-004…ADR-007 (**Proposed** — planned v2 work) |

## Workflow

```
1. SPECIFY   requirements.md + openapi.yaml + assumptions.md + ADRs   (done before code)
2. DESIGN    design.md (components, flows, config)                    (done before code)
3. IMPLEMENT code in src/ derived from the spec (IDs referenced in Javadoc)
4. TEST      tests per FR/NFR, CrazySupplier stubbed with WireMock
5. VERIFY    ./mvnw verify  →  contract parity test + full suite green
6. TRACE     matrix below updated; any spec change bumps the spec version
```

## Traceability matrix (FR/NFR → automated test)

| Requirement | Test(s) |
|---|---|
| FR-001 create | `FlightCrudIntegrationTest.createReturns201WithLocation` |
| FR-002 read | `FlightCrudIntegrationTest.getByIdReturnsFlightOr404` |
| FR-003 update | `FlightCrudIntegrationTest.updateReplacesFlightOr404` |
| FR-004 delete | `FlightCrudIntegrationTest.deleteRemovesFlightOr404` |
| FR-005 search filters | `FlightSearchIntegrationTest` (origin, destination, airline, departure/arrival ranges, combined) |
| FR-006 ordering | `FlightSearchIntegrationTest.resultsSortedByDepartureTimeThenAirline` |
| FR-007a–f validation | `FlightValidationTest` (one test method per letter) |
| FR-008/009 error format | `FlightValidationTest.errorResponsesUseProblemJson`, `FlightCrudIntegrationTest.unknownRouteReturnsProblemJson` |
| FR-100 combined search | `CrazySupplierSearchIntegrationTest.combinedSearchMergesBothSources` |
| FR-101 request shape | `CrazySupplierClientTest.sendsExpectedRequest` (WireMock body assertion) |
| FR-102 response mapping | `CrazySupplierClientTest.mapsOffers` + `CrazySupplierMappingTest` |
| FR-103 one record per offer | `CrazySupplierMappingTest.inboundDateTimeBecomesArrivalTime` |
| FR-104 filter parity | `FlightSearchServiceTest` + `CrazySupplierSearchIntegrationTest.airlineFilterAppliesToSupplierResults` |
| FR-105 fail-open | `CrazySupplierClientTest.onHttpErrorReturnsEmpty`, `onTimeoutReturnsEmpty` + `CrazySupplierSearchIntegrationTest.supplierDownStillReturnsOwnFlights` |
| FR-106 null ids | `CrazySupplierSearchIntegrationTest.supplierOffersHaveNullId` |
| FR-107 toggle | `FlightSearchServiceTest.disabledSupplierIsNotCalled` |
| FR-108 timeouts | `CrazySupplierClientTest.onTimeoutReturnsEmpty` (read-timeout budget) |
| FR-109 no dedup | `CrazySupplierSearchIntegrationTest.duplicatesAreKept` |
| NFR-001 OpenAPI docs + parity | `OpenApiContractTest.generatedDocsCoverContractOperations`, `searchExposesContractParameters`, `swaggerUiIsServed` |
| NFR-002 in-memory H2 | `FlightApiApplicationTests.contextLoads` (H2 datasource) + repository round-trip in CRUD test |
| NFR-004 problem+json | `FlightValidationTest.errorResponsesUseProblemJson` |
| NFR-005 offline suite | entire `./mvnw verify` run (WireMock only, no external network) |
| NFR-007 Java 25 / Boot 4.2.1 | `pom.xml` (enforced by toolchain/`--release 25`) |

### PLANNED (v2 — specified in [`roadmap.md`](roadmap.md), **not implemented**, no tests yet)

These draft IDs live in [`requirements.md`](requirements.md) §6 only; they are
not in `openapi.yaml`, not in the main design sections, and have no tests.
Each row becomes a real row above when its task (T-x) lands.

| Requirement | Planned test(s) | Task |
|---|---|---|
| NFR-008 authentication | `SecurityIntegrationTest` (401/valid key/bypass) | T-1 |
| NFR-009 rate limiting | `RateLimitIntegrationTest` (429 + `Retry-After`/`X-RateLimit-*`) | T-1 |
| FR-110 supplier retries | `CrazySupplierResilienceTest` (attempts + backoff, no retry on 4xx) | T-2 |
| FR-111 circuit breaker | `CrazySupplierResilienceTest` (open → skipped, `X-Supplier-Status`) | T-2 |
| FR-112 de-duplication | `DeduplicationTest` (own wins, ±10 min tolerance, toggle) | T-3 |
| FR-010 pagination | `PaginationIntegrationTest` (envelope, bounds, 400, totals) | T-4 |
