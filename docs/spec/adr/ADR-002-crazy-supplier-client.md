# ADR-002: CrazySupplier client — Spring RestClient, explicit timeouts, fail-open

* **Status**: Accepted (2026-12-30)
* **Context**: Step 2 requires combining an external supplier (never persisted)
  with own data in the search API, in a production-ready way. The supplier may
  be slow, down or return garbage; a search must stay useful.
* **Decision**:
  * A dedicated `CrazySupplierClient` built on Spring's **`RestClient`** with a
    JDK `HttpClient` request factory and **explicit connect (2s) / read (3s)
    timeouts** (configurable, FR-108) — a single attempt, no retries (A-011).
  * **Fail-open** (A-010): any transport, HTTP or mapping failure is caught at
    the client boundary, logged at `WARN`, and mapped to an empty result, so the
    search returns own data with `200 OK` (FR-105).
  * The base URL is configuration (`crazy-supplier.base-url`), which lets tests
    point the client at a **WireMock** stub — no test ever touches the network.
  * Response parsing accepts **array or single object** offers (A-001) and
    date **or** date-time CET values (A-002) to tolerate the ambiguous contract.
* **Consequences**:
  * ✅ Bounded latency (≤ connect + read budget), predictable degradation.
  * ✅ Fully offline test suite; WireMock verifies request shape (`from`, `to`,
    `outboundDate`, `inboundDate`) and failure modes.
  * ❌ No retries/circuit breaker — added later via resilience4j without
    changing the client's public method (`List<Flight> search(...)`).
  * ❌ Fail-open can hide supplier outages from clients — mitigated by `WARN`
    logs (alerting on that log is the operational hook).
* **Alternatives considered**: WebClient (reactive stack unnecessary in MVC),
  Feign (extra dependency, no benefit here), fail-closed 502 (violates the
  "search stays useful" goal), Spring Cloud Circuit Breaker (heavier than needed
  for one call per search).
