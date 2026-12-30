# Specification — flight-api-v2

Spec-driven development workspace for the *Flight Data Management Application*
challenge. **Specs are written first; code and tests follow and are traced back
to spec IDs.**

## Documents

| Document | Purpose |
|---|---|
| [`requirements.md`](requirements.md) | Functional (FR-xxx) & non-functional (NFR-xxx) requirements with acceptance criteria |
| [`openapi.yaml`](openapi.yaml) | **API contract** (OpenAPI 3.1) — source of truth for the API surface |
| [`design.md`](design.md) | Architecture, components, search flow, time zones, error model, config, test strategy |
| [`assumptions.md`](assumptions.md) | A-001…A-018 — every open point of the challenge and how it was resolved |
| [`adr/`](adr/) | Decision records: ADR-001 (H2 in-memory), ADR-002 (CrazySupplier client), ADR-003 (contract-first OpenAPI) |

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
| NFR-002 in-memory H2 | `FlightApiV2ApplicationTests.contextLoads` (H2 datasource) + repository round-trip in CRUD test |
| NFR-004 problem+json | `FlightValidationTest.errorResponsesUseProblemJson` |
| NFR-005 offline suite | entire `./mvnw verify` run (WireMock only, no external network) |
| NFR-007 Java 25 / Boot 4.2.1 | `pom.xml` (enforced by toolchain/`--release 25`) |
