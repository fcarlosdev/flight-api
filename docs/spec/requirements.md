# Requirements Specification — flight-api

| | |
|---|---|
| **Status** | Approved |
| **Version** | 1.1 (2026-12-30) |
| **Changelog** | 1.1 — added §6 *planned (v2)* requirements (FR-010, FR-110…NFR-009), NFR-005 scoped to implemented requirements; no behavioural change · 1.0 — initial |
| **Source** | `challenge_flight_api.pdf` (Step 1: Flight Data API, Step 2: CrazySupplier integration) |
| **Contract** | [`openapi.yaml`](openapi.yaml) (OpenAPI 3.1) |
| **Traceability** | [`README.md`](README.md) → Traceability matrix (FR → test) |

Every requirement has a stable ID (`FR-xxx`, `NFR-xxx`). IDs are referenced by the
OpenAPI contract, the design document, the tests, and the traceability matrix.
Changes to requirements require bumping the version above.

---

## 1. Domain model

A **flight record** has the following fields:

| Field | Type | Format / Constraints | Notes |
|---|---|---|---|
| `id` | integer (int64) | auto-generated | Absent (`null`) for CrazySupplier results (FR-106) |
| `airline` | string | 1–100 chars, non-blank | Airline name |
| `supplier` | string | 1–100 chars, non-blank | Supplier providing the data (e.g. `CrazySupplier`) |
| `fare` | number | ≥ 0, max 2 decimals | **Total** price of the flight (tax included) |
| `departureAirport` | string | exactly 3 letters `[A-Za-z]{3}` | Normalised to upper case (A-007) |
| `destinationAirport` | string | exactly 3 letters `[A-Za-z]{3}` | Normalised to upper case (A-007) |
| `departureTime` | string | `ISO_DATE_TIME`, **UTC** | Missing offset ⇒ interpreted as UTC (A-006) |
| `arrivalTime` | string | `ISO_DATE_TIME`, **UTC** | Must be after `departureTime` |

## 2. Functional requirements — Step 1 (own flight data)

**FR-001 — Create flight.** `POST /api/v1/flights` persists a flight record and
returns `201 Created` with the created record in the body and a `Location` header
pointing at `/api/v1/flights/{id}`.

**FR-002 — Read flight.** `GET /api/v1/flights/{id}` returns `200 OK` with the
record, or `404 Not Found` (RFC 9457 problem) when the id does not exist.

**FR-003 — Update flight.** `PUT /api/v1/flights/{id}` performs a **full**
replacement of the record and returns `200 OK` with the updated record;
`404 Not Found` when the id does not exist.

**FR-004 — Delete flight.** `DELETE /api/v1/flights/{id}` returns `204 No Content`;
`404 Not Found` when the id does not exist. Repeating the call stays `404`.

**FR-005 — Search / filter.** `GET /api/v1/flights` accepts the following **optional**
query parameters, combined with AND semantics. All filters may be omitted
(⇒ all own flights are returned):

| Parameter | Type | Semantics |
|---|---|---|
| `origin` | airport code | matches `departureAirport` (case-insensitive) |
| `destination` | airport code | matches `destinationAirport` (case-insensitive) |
| `airline` | string | matches `airline` (case-insensitive, exact) |
| `departureFrom` | ISO date-time (UTC) | `departureTime >= departureFrom` |
| `departureTo` | ISO date-time (UTC) | `departureTime <= departureTo` |
| `arrivalFrom` | ISO date-time (UTC) | `arrivalTime >= arrivalFrom` |
| `arrivalTo` | ISO date-time (UTC) | `arrivalTime <= arrivalTo` |

**FR-006 — Ordering.** Search results are sorted by `departureTime` ascending,
then `airline` ascending. The order is stable for equal keys.

**FR-007 — Validation (`400 Bad Request`).** All of the following produce a
`400` RFC 9457 `application/problem+json` response whose body contains an
`errors` object (field → message):

- `FR-007a` — missing required field, blank `airline`/`supplier`, length > 100.
- `FR-007b` — airport code that is not exactly 3 letters.
- `FR-007c` — `fare` < 0 or more than 2 decimal places.
- `FR-007d` — `departureTime`/`arrivalTime` not parseable as `ISO_DATE_TIME`.
- `FR-007e` — `arrivalTime` not strictly after `departureTime`.
- `FR-007f` — search range invalid (`departureFrom` > `departureTo`, or
  `arrivalFrom` > `arrivalTo`), or any search parameter not parseable.

**FR-008 — Error format.** Every error response uses RFC 9457
`application/problem+json` with at least `type`, `title`, `status`, `detail`.
Validation errors additionally carry `errors` (FR-007).

**FR-009 — Unknown resource.** Requests to unknown routes return `404` in the
same problem format; malformed JSON bodies return `400`.

## 3. Functional requirements — Step 2 (CrazySupplier)

**FR-100 — Combined search.** When a search request supplies **both** `origin`
and `destination`, the response contains the own (database) matches **plus** the
CrazySupplier matches. If either is missing, only the own data is queried
(CrazySupplier cannot be called without a route, A-008).

**FR-101 — CrazySupplier call.** The client sends
`POST {crazy-supplier.base-url}/flights` with JSON body:

```json
{ "from": "MAD", "to": "LHR", "outboundDate": "2027-06-01", "inboundDate": "2027-06-01" }
```

- `from`/`to` = `origin`/`destination` (upper-cased).
- `outboundDate` = date (CET) of `departureFrom` if given, else **today in CET** (A-003).
- `inboundDate` = date (CET) of `arrivalFrom` if given, else `outboundDate` (A-004).
- Dates use `ISO_LOCAL_DATE` in the **CET** time zone.

**FR-102 — Response mapping.** Each CrazySupplier offer maps to a flight as:

| CrazySupplier | Flight | Rule |
|---|---|---|
| `carrier` | `airline` | as-is |
| `CrazySupplier` (constant) | `supplier` | supplier name from the challenge |
| `basePrice + tax` | `fare` | rounded to 2 decimals (A-009) |
| `departureAirportName` | `departureAirport` | 3-letter code, normalised |
| `arrivalAirportName` | `destinationAirport` | 3-letter code, normalised |
| `outboundDateTime` | `departureTime` | CET local date(-time) → UTC (A-002) |
| `inboundDateTime` | `arrivalTime` | CET local date(-time) → UTC (A-002) |
| *(none)* | `id` | `null` (FR-106) |

**FR-103 — One record per offer.** Each CrazySupplier offer yields exactly **one**
flight: `outboundDateTime` becomes the departure, `inboundDateTime` is read as
the arrival of that same flight (A-005); no separate return-trip record is
created, and no inbound data beyond the arrival timestamp is exposed.

**FR-104 — Filter parity.** Filters not expressible in the CrazySupplier API
(`airline`, departure/arrival ranges) are applied **in-process** to its results,
so FR-005's AND semantics hold across both sources.

**FR-105 — Graceful degradation.** On connect/read timeout, HTTP 4xx/5xx, or a
malformed/unexpected response, the search still returns `200 OK` with the own
results; the failure is logged at `WARN`. The client never fails the request
(fail-open, A-010).

**FR-106 — No ids for supplier results.** CrazySupplier flights are returned
with `id: null` (they are not persisted).

**FR-107 — Toggle.** `crazy-supplier.enabled=false` disables the external call
entirely; search behaves as FR-100 with only own data (used by tests).

**FR-108 — Resilience budget.** The external call obeys
`connect-timeout` (default **2s**) and `read-timeout` (default **3s**); a single
attempt, no retries (A-011).

**FR-109 — Duplicates are kept.** Identical flights from both sources are both
returned; no de-duplication is performed (A-012).

## 4. Non-functional requirements

| ID | Requirement |
|---|---|
| **NFR-001** | The API is documented with OpenAPI 3.1: static contract in [`openapi.yaml`](openapi.yaml) (source of truth), live docs served at `/v3/api-docs` and Swagger UI at `/swagger-ui.html`. A contract test enforces that the generated docs contain every path/operation of the static contract. |
| **NFR-002** | Storage is an **in-memory H2** database for this iteration (schema created at startup); persistence is isolated behind Spring Data JPA so a persistent RDBMS can be swapped without touching the domain (ADR-001). |
| **NFR-003** | All externalised configuration lives in `application.yml` and is overridable via environment variables (`CRAZY_SUPPLIER_BASE_URL`, `CRAZY_SUPPLIER_ENABLED`, …). |
| **NFR-004** | All error responses follow FR-008 (`application/problem+json`). |
| **NFR-005** | Every FR has at least one automated test; `./mvnw verify` is green with no network access required (CrazySupplier is stubbed with WireMock). Applies to **implemented** FRs; the §6 planned initiatives gain their own tests when implemented. |
| **NFR-006** | The service starts on port 8080 (configurable), logs request-relevant events and the CrazySupplier degradation warnings (FR-105) at `WARN`, and never logs full stack traces of expected external failures. |
| **NFR-007** | Java 25 (LTS), Spring Boot 4.2.1, Maven wrapper. |

## 5. Key acceptance scenarios

```
Scenario: CRUD round-trip (FR-001..FR-004)
  Given a valid flight payload
  When POST /api/v1/flights is called
  Then 201 + Location are returned and GET /api/v1/flights/{id} returns the same flight
  When the flight is updated with PUT
  Then 200 and the new values are returned
  When it is deleted
  Then 204, then GET returns 404

Scenario: search combines own + CrazySupplier data (FR-100, FR-102)
  Given the database contains IB2821 MAD->LHR departing 2027-06-01T07:30:00Z
  And CrazySupplier is stubbed to return carrier "BA", basePrice 100, tax 20,
      outboundDateTime "2027-06-01T09:00:00" (CET)
  When GET /api/v1/flights?origin=MAD&destination=LHR&departureFrom=2027-06-01T00:00:00Z is called
  Then the response holds both flights, sorted by departureTime
  And the CrazySupplier flight has fare 120.00, supplier "CrazySupplier",
      departureTime 2027-06-01T07:00:00Z (CEST→UTC), id null

Scenario: CrazySupplier is down (FR-105)
  Given CrazySupplier times out
  When a combined search is executed
  Then 200 OK is returned with only the own flights and a WARN is logged

Scenario: invalid input (FR-007)
  Given a payload with departureAirport "MAD1" and fare -5
  When POST /api/v1/flights is called
  Then 400 application/problem+json with errors for both fields
```

---

## 6. Planned requirements (v2 — not implemented)

The following IDs are **specified but not implemented** in v1. They were out of
scope under assumptions A-011, A-012, A-015 and A-016; each is now planned as
its **own implementation task** in [`roadmap.md`](roadmap.md), with the
decision recorded in an ADR (`Status: Proposed`). The contract
(`openapi.yaml`), the main design sections and the traceability matrix
deliberately do not contain them yet — they move into the sections above when
their task lands.

| Draft ID | Requirement (summary) | Task | Decision |
|---|---|---|---|
| **NFR-008** | **Authentication** — every `/api/v1/**` call presents an `X-API-Key`; missing/unknown key → `401` problem+json; keys from configuration, `security.enabled=false` bypass | T-1 | [ADR-005](adr/ADR-005-authentication-rate-limiting.md) |
| **NFR-009** | **Rate limiting** — per-caller buckets (stricter for search than CRUD); over limit → `429` + `Retry-After` + `X-RateLimit-Limit`/`X-RateLimit-Remaining` | T-1 | [ADR-005](adr/ADR-005-authentication-rate-limiting.md) |
| **FR-110** | **Supplier retries** — ≤2 attempts, exponential backoff with jitter, only on connect/timeout/5xx, under an overall deadline (amends FR-108) | T-2 | [ADR-006](adr/ADR-006-supplier-resilience.md) |
| **FR-111** | **Supplier circuit breaker** — opens after repeated failures; while open the supplier is skipped and fail-open (FR-105) still applies (amends FR-108) | T-2 | [ADR-006](adr/ADR-006-supplier-resilience.md) |
| **FR-112** | **De-duplication** — a supplier offer matching an own record (airline + route, departure/arrival within ±10 min) is dropped; the own record wins (supersedes FR-109) | T-3 | [ADR-007](adr/ADR-007-deduplication.md) |
| **FR-010** | **Pagination** — `page`/`size` on search; `200` becomes the envelope `{items, page, size, totalElements, totalPages}` — breaking → contract `v3.0.0` (extends FR-007f, supersedes A-015) | T-4 | [ADR-004](adr/ADR-004-pagination.md) |

IDs above are **drafts but stable**: rows move into §2/§3/§4 (and FR-108 /
FR-109 are rewritten) when the corresponding task is implemented. Sequencing,
per-task acceptance criteria, contract deltas and pitfalls:
[`roadmap.md`](roadmap.md).
