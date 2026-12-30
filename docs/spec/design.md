# Design — flight-api-v2

Derived from [`requirements.md`](requirements.md); decisions recorded as ADRs in
[`adr/`](adr/). The API surface is defined in [`openapi.yaml`](openapi.yaml).

## 1. Technology stack

| Concern | Choice | Note |
|---|---|---|
| Language | Java 25 (LTS) | compiled with `--release 25` |
| Framework | Spring Boot 4.2.1 (Maven wrapper) | Web MVC, Validation, Data JPA |
| Database | H2 **in-memory** (`jdbc:h2:mem:flightdb`) | ADR-001 |
| HTTP client | Spring `RestClient` + JDK `HttpClient` (explicit timeouts) | ADR-002 |
| API docs | springdoc-openapi 3.x → `/v3/api-docs`, Swagger UI | ADR-003 |
| Tests | JUnit 5, AssertJ, Mockito, MockMvc, **WireMock** (stubbed CrazySupplier) | NFR-005 |

## 2. Component structure

```
com.example.flightapi
├── FlightApiV2Application          # entry point + Clock bean (UTC)
├── config
│   ├── CrazySupplierProperties     # crazy-supplier.* (enabled, base-url, timeouts)
│   ├── RestClientConfig            # RestClient wired with connect/read timeouts
│   └── DemoDataSeeder              # optional demo flights (enabled by flag)
├── web
│   ├── FlightController            # /api/v1/flights (CRUD + search)
│   ├── dto                         # FlightRequest, FlightResponse, SearchParams, errors
│   └── error
│       ├── GlobalExceptionHandler  # RFC 9457 problem+json (FR-008)
│       ├── FlightNotFoundException # 404
│       └── InvalidFieldException   # 400 with field name (FR-007)
├── domain
│   └── Flight                      # JPA entity (id, airline, supplier, fare,
│                                   #   airports, departure/arrival Instant)
├── repository
│   └── FlightRepository            # JPA + JpaSpecificationExecutor (dynamic filters)
├── service
│   ├── FlightService               # CRUD + validation (FR-007) + own-side search
│   └── FlightSearchService         # orchestrates own + CrazySupplier merge (FR-100..109)
├── client
│   ├── CrazySupplierClient         # POST /flights, timeouts, fail-open (FR-105, 108)
│   └── CrazySupplierDto            # request/response records (A-001, A-002)
└── mapper
    └── FlightMapper                # entity ⇄ response, CrazySupplier offer → Flight
```

Layering rule: **controller → service → repository/client**; DTOs never leak
into the repository and entities never leak to the wire.

## 3. Search flow (FR-100 … FR-109)

```
Client                FlightController      FlightSearchService         CrazySupplierClient        Repository
  | GET /api/v1/flights?...                      |                              |                      |
  |-------------------------------------------->|                              |                      |
  |                       1. parse + validate params (FR-007f)                |                      |
  |                       2. ----------------------------------------------->| own matches          |
  |                                               |<--------------------------| (Specifications)     |
  |                       3. if enabled && origin && destination (FR-100, A-008)
  |                                               |  POST {base-url}/flights   |
  |                                               |     from,to,outboundDate,  |
  |                                               |     inboundDate (CET)       |
  |                                               |--------------------------->|
  |                                               |     200 array / 4xx / 5xx / timeout
  |                                               |<---------------------------|
  |                       4. map offers → flights (FR-102, fare=base+tax, CET→UTC)
  |                          filter by airline/time ranges (FR-104)
  |                          on failure: log WARN, continue with own data (FR-105)
  |                       5. merge + sort by departureTime, airline (FR-006)
  |<------------------------ 200 [ ...flights ] ------------------------------|
```

### Filter derivation for the CrazySupplier request

| Input | Request field |
|---|---|
| `origin` | `from` (upper case) |
| `destination` | `to` (upper case) |
| `departureFrom` date in CET, else **today (CET)** | `outboundDate` |
| `arrivalFrom` date in CET, else `outboundDate` | `inboundDate` |

## 4. Time zone handling

* Own data is stored as `Instant` (UTC) and serialised as ISO-8601 with `Z`
  (`2027-06-01T07:30:00Z`) — the challenge's *ISO_DATE_TIME, UTC*.
* CrazySupplier uses **CET** wall-clock values → parsed as
  `LocalDate`/`LocalDateTime` in `ZoneId.of("CET")` → converted with
  `toInstant()` → UTC. During CEST (summer) CET = UTC+2, so
  `2027-06-01T09:00:00` ⇒ `2027-06-01T07:00:00Z` (covered by tests).
* "Today" for `outboundDate` is computed on a `Clock` bean (UTC), re-zoned to
  CET, so tests can pin the clock.

## 5. Error model (FR-008, NFR-004)

| Case | Status | Content-Type | Extra |
|---|---|---|---|
| Bean-validation failure (POST/PUT body) | 400 | `application/problem+json` | `errors: {field: message}` |
| Bad date-time / range / code in body or query | 400 | `application/problem+json` | `errors: {field: message}` |
| Malformed JSON, bad path/query type | 400 | `application/problem+json` | `detail` |
| Unknown flight id | 404 | `application/problem+json` | `type: …/not-found` |
| Unknown route | 404 | `application/problem+json` | Spring default |
| CrazySupplier failure | *(none — FR-105)* | — | own results + `WARN` log |

## 6. Configuration

| Property | Default | Env var | Purpose |
|---|---|---|---|
| `crazy-supplier.enabled` | `true` | `CRAZY_SUPPLIER_ENABLED` | toggle external call (FR-107) |
| `crazy-supplier.base-url` | `https://api.crazy-supplier.com` | `CRAZY_SUPPLIER_BASE_URL` | endpoint base (tests point it at WireMock) |
| `crazy-supplier.connect-timeout` | `2s` | `CRAZY_SUPPLIER_CONNECT_TIMEOUT` | FR-108 |
| `crazy-supplier.read-timeout` | `3s` | `CRAZY_SUPPLIER_READ_TIMEOUT` | FR-108 |
| `app.seed.enabled` | `false` | `APP_SEED_ENABLED` | demo data (A-018) |
| `server.port` | `8080` | `SERVER_PORT` | HTTP port |

## 7. Persistence (ADR-001)

* Single table `flight`, `ddl-auto=create-drop` on H2 in-memory — the schema is
  recreated on every boot (in-memory requirement, NFR-002).
* `FlightRepository extends JpaRepository<Flight, Long> + JpaSpecificationExecutor<Flight>`
  so filters are composed dynamically (`origin`, `destination`, `airline`,
  time ranges) without string-concatenated JPQL.
* Moving to a persistent DB later = swap the H2 dependency + Flyway migrations;
  no domain/service/controller change.

## 8. Test strategy (NFR-005)

| Layer | Test | Verifies |
|---|---|---|
| Unit | `FlightMapperTest`, `CrazySupplierMappingTest` | fare = base+tax, CET→UTC, date-only fallback, array/object response |
| Unit | `FlightSearchServiceTest` (Mockito) | merge, filter parity, fail-open, toggle off |
| Slice | `FlightValidationTest` (`@SpringBootTest`+MockMvc) | FR-007 a–f, FR-008 format |
| Integration | `FlightCrudIntegrationTest` | FR-001..004 against H2 |
| Integration | `FlightSearchIntegrationTest` | FR-005/006 own-side search |
| Integration | `CrazySupplierSearchIntegrationTest` (WireMock) | FR-100..106, FR-109 end-to-end |
| Contract | `OpenApiContractTest` | NFR-001: generated `/v3/api-docs` ⊇ static `openapi.yaml` |

All tests run offline: CrazySupplier is always a local WireMock stub (NFR-005).
