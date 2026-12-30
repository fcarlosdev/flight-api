# Assumptions — flight-api

The challenge document leaves several points open. These assumptions were made
to reach a production-ready implementation; each one is referenced from
[`requirements.md`](requirements.md) and, where relevant, covered by tests.

| ID | Assumption | Rationale |
|---|---|---|
| **A-001** | The CrazySupplier response is a **JSON array** of offers; a single JSON object is also accepted and treated as a one-element array. | The challenge lists response fields in the singular but does not state the shape; accepting both makes the client robust. |
| **A-002** | `outboundDateTime` / `inboundDateTime` are named *DateTime* but documented as `ISO_LOCAL_DATE` in CET. The client **parses both**: a date-only value becomes `00:00` local time, a date-time value is taken as CET wall-clock time; either is then converted to UTC. | Removes ambiguity without guessing wrong. |
| **A-003** | `outboundDate` = date of the `departureFrom` filter (in CET), else **today in CET**. | CrazySupplier requires an exact date; defaulting to "today" keeps combined search working for unfiltered queries. |
| **A-004** | `inboundDate` = date of the `arrivalFrom` filter (in CET), else the same as `outboundDate`. | The API requires the field even for one-way searches. |
| **A-005** | Each offer maps to a **single** flight: `outboundDateTime` → departure, `inboundDateTime` → arrival of that flight (the challenge's arrival/destination pairing); no separate return-trip record is created. | Our model is a single segment (one departure + one arrival); the challenge exposes exactly two timestamps per offer. |
| **A-006** | Date-times **without** an offset are interpreted as **UTC** (the challenge mandates UTC for its own records). | Keeps `2027-06-01T07:30:00` unambiguous. |
| **A-007** | Airport codes are normalised to **upper case** on write and on search (`mad` matches `MAD`). | The challenge only requires "3-letter code"; case-insensitive input is friendlier and matches typical airport code usage. |
| **A-008** | CrazySupplier is queried only when **both** `origin` and `destination` are supplied. | Its API requires `from` and `to`. |
| **A-009** | CrazySupplier `fare` = `basePrice + tax`, rounded half-up to 2 decimals; stored/presented as a decimal with 2 decimals. | The challenge states tax "should be added to the basePrice". |
| **A-010** | External failures are **fail-open**: return own data with `200` + `WARN` log instead of `502/503`. | A search API should degrade, not fail, when one source is unavailable. |
| **A-011** | One attempt per search, no retry/circuit-breaker in this iteration (timeout budget is explicit, FR-108). *Planned to change: FR-110/FR-111 (roadmap T-2, [ADR-006](adr/ADR-006-supplier-resilience.md)) add bounded retries + circuit breaker under an overall deadline.* | Keeps latency bounded; resilience4j can be added later (see ADR-002). |
| **A-012** | No de-duplication between own and supplier results. *Superseded when FR-112 lands (roadmap T-3, [ADR-007](adr/ADR-007-deduplication.md)): tolerant cross-source match, own record wins.* | Not requested; dedup rules (fuzzy match on times/carrier) are a product decision. |
| **A-013** | `fare` must be **≥ 0** (zero allowed), max 2 decimals; no currency field (implicitly one currency). | The challenge does not mention currency or bounds. |
| **A-014** | Ids are auto-generated `Long` (DB identity); `PUT` requires all fields (full update, no PATCH). | "Insert, update" is described without id semantics; full replace is the simplest correct REST update. |
| **A-015** | No pagination in v1 — search returns the full (bounded by data volume) result list. *Planned to change: FR-010 (roadmap T-4, [ADR-004](adr/ADR-004-pagination.md)) adds `page`/`size` with an envelope response — breaking → contract v3.0.0.* | The challenge does not mention paging; noted as future work in the README. |
| **A-016** | Authentication/authorization, rate limiting and auditing are out of scope. *Planned: NFR-008/NFR-009 (roadmap T-1, [ADR-005](adr/ADR-005-authentication-rate-limiting.md)) add API-key auth + rate limiting; auditing stays out of scope.* | Not part of the challenge. |
| **A-017** | The `supplier` field of an **own** flight is client-provided on insert (the challenge lists it as a record field); CrazySupplier results always get supplier `CrazySupplier`. | Directly follows the field list in Step 1 + Step 2. |
| **A-018** | Optional demo seed data is inserted only when `app.seed.enabled=true` (off by default, off in tests). | Keeps tests deterministic while allowing a quick demo run. |
| **A-019** | The CrazySupplier `RestClient` uses the JDK client pinned to **HTTP/1.1**. Additionally, `pom.xml` re-imports the Jetty **11** BOM (test scope only) because WireMock 3.x runs on Jetty 11 while Spring Boot 4's BOM pins Jetty 12 — without the override WireMock starts with a mixed classpath and fails. The application itself runs on Tomcat, so nothing else is affected. | Predictable framing for a simple POST API; the BOM override is a known test-tooling workaround documented here so it is not mistaken for dead configuration. |
