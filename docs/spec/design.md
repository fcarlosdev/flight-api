# Design — flight-api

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
├── FlightApiApplication          # entry point + Clock bean (UTC)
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

---

## 9. Planned design (v2 — not implemented)

Everything below is **specified but not implemented** — it belongs to the four
roadmap tasks in [`roadmap.md`](roadmap.md) (T-1…T-4), each implemented in its
own session/PR. The decisions are recorded in
[`adr/`](adr/) ADR-004…ADR-007 (`Status: Proposed`). `openapi.yaml` does not
contain these behaviours yet; when a task lands, its §9 rows are promoted into
the main sections above and §9 keeps only the remaining tasks.

### 9.1 Pipeline insertion points

```
parse (FR-007f)
  → own query (FR-002 / FR-006)
  → supplier call (FR-101) ── wrapped by resilience4j Retry + CircuitBreaker   [T-2: FR-110/FR-111]
  → map + filter in process (FR-102 / FR-104)
  → merge + supplier-only filter (FR-103)
  → DE-DUPLICATE cross-source, own record wins (FR-112)                        [T-3]
  → sort (FR-006)
  → SLICE page/size → envelope response (FR-010)                              [T-4]

HTTP edge (before the controller):                                          [T-1]
  RateLimitFilter (NFR-009) → ApiKeyAuth filter (NFR-008) → FlightController
```

Dedup runs **before** pagination so `totalElements` counts unique flights —
this is why T-4 depends on T-3.

### 9.2 Planned components

| Component | Package | Task | Notes |
|---|---|---|---|
| `ResilienceConfig` | `config` | T-2 | resilience4j `Retry` + `CircuitBreaker` instances built from `CrazySupplierProperties`; decorates the existing client call — `CrazySupplierClient`'s signature and fail-open boundary stay unchanged |
| `SecurityConfig` | `config` | T-1 | stateless `SecurityFilterChain`: `X-API-Key` header check, CSRF off, no sessions, `security.enabled=false` bypass, docs endpoints (`/v3/api-docs`, `/swagger-ui/**`) permitted |
| `RateLimitFilter` | `web` (new) | T-1 | resilience4j `RateLimiter` keyed by API key (client IP before auth); emits `429` problem+json + `Retry-After` + `X-RateLimit-Limit`/`X-RateLimit-Remaining` |
| `Deduplicator` | `service` (new) | T-3 | pure static helper `merge(List<Flight> own, List<Flight> supplier)`; tolerant match key (ADR-007); toggled by `app.search.dedup.*` |
| `FlightPage` | `web.dto` (new) | T-4 | envelope record `{items, page, size, totalElements, totalPages}`; `FlightSearchService` returns it instead of `List<Flight>` |

Existing components touched: `FlightSearchService.search()` gains the dedup
step (T-3) and the slice step (T-4); `FlightValidationAdvice` gains `401`/`429`
rendering (T-1); `CrazySupplierClient` reports a supplier status used for the
`X-Supplier-Status` header (T-2).

### 9.3 Planned error-model additions

| HTTP | `type` (RFC 9457) | When | Task |
|---|---|---|---|
| `401` | `…/unauthorized` | Missing or unknown `X-API-Key` on `/api/v1/**` | T-1 |
| `429` | `…/rate-limit-exceeded` | Caller over its bucket; plus `Retry-After`, `X-RateLimit-Limit`, `X-RateLimit-Remaining` headers | T-1 |
| `400` | `…/validation-failed` (existing) | Invalid `page`/`size` query params (extends FR-007f) | T-4 |

Search `200` additionally gains the `X-Supplier-Status` response header
(`closed` | `degraded` | `open` | `disabled`) — T-2.

### 9.4 Planned configuration keys

| Key | Planned default | Task |
|---|---|---|
| `security.enabled` | `true` (`false` in tests/dev) | T-1 |
| `security.api-keys` | `[]` (list of valid keys) | T-1 |
| `rate-limit.search.*` (requests per period, period, burst) | stricter bucket, e.g. 60/min | T-1 |
| `rate-limit.crud.*` | looser bucket, e.g. 120/min | T-1 |
| `crazy-supplier.overall-deadline` | `5s` | T-2 |
| `crazy-supplier.retry.*` (max-attempts, initial/max backoff) | 2, 200ms, 1s | T-2 |
| `crazy-supplier.circuit-breaker.*` (window, failure-rate, open-duration, slow-call) | 10, 50%, 10s, 3s | T-2 |
| `app.search.dedup.enabled` | `true` | T-3 |
| `app.search.dedup.time-tolerance` | `PT10M` | T-3 |
| `page`/`size` defaults and max (constants or config) | 0 / 20 / 100 | T-4 |

### 9.5 Planned tests

| Test | Verifies | Task |
|---|---|---|
| `SecurityIntegrationTest` | 401 on missing/unknown key, 200 on valid key, bypass with `security.enabled=false` | T-1 |
| `RateLimitIntegrationTest` | 429 + `Retry-After`/`X-RateLimit-*` after the bucket empties; search bucket stricter than CRUD | T-1 |
| `CrazySupplierResilienceTest` (WireMock) | ≤2 attempts + backoff, no retry on 4xx, breaker opens and skips the call, `X-Supplier-Status` values, fail-open preserved | T-2 |
| `DeduplicationTest` | same flight from both sources → one row (own keeps `id`), ±10 min tolerance, toggle off, own-vs-own untouched | T-3 |
| `PaginationIntegrationTest` | envelope fields, page beyond end → empty `items`, invalid `page`/`size` → 400, stable/disjoint pages, totals after dedup | T-4 |
| `OpenApiContractTest` (extended) | each task's contract delta (T-1 securitySchemes + 401/429, T-2 `X-Supplier-Status`, T-4 `page`/`size` + `FlightPage`) | per task |
