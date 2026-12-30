# ADR-006: Supplier resilience — resilience4j retry + circuit breaker under an overall deadline

* **Status**: Proposed (2026-12-30) — planned as roadmap task T-2
* **Context**: A-011/FR-108 fix **one attempt** with explicit 2s/3s timeouts.
  A transient supplier blip therefore degrades that search to own-data-only,
  and a hard-down supplier is redialed on *every* search, wasting the latency
  budget each time. ADR-002 already earmarked resilience4j as the future
  mechanism "without changing the client's public method
  `List<Flight> search(...)`".
* **Decision** (planned):
  * Wrap the existing call with resilience4j **Retry** — max 2 attempts,
    exponential backoff with jitter (base 200ms, cap 1s), retried only on
    connect failure, timeout, IO error or `5xx`; **never** on `4xx` or
    malformed-body failures — and a **CircuitBreaker** — sliding window 10,
    50% failure threshold, slow-call 3s, open 10s, 3 half-open probes.
  * An **overall deadline** (`crazy-supplier.overall-deadline`, default 5s)
    caps the whole decorated call, so retries keep the search latency budget
    explicit.
  * **Fail-open (FR-105) preserved** at the outer boundary: retries exhausted
    or breaker OPEN ⇒ empty supplier result + `WARN`, never an exception; while
    OPEN the call is not attempted at all.
  * A `X-Supplier-Status` header (`closed|degraded|open|disabled`) exposes the
    state on search responses, giving clients/monitoring a signal beyond the
    WARN log (the operational hook ADR-002 was missing).
  * FR-108 is amended: "single attempt, no retries" → "bounded attempts under
    an overall deadline".
* **Consequences**:
  * ✅ Transient failures stop leaking into responses; a hard-down supplier
    stops consuming latency on every search.
  * ✅ Client signature, fail-open contract and offline WireMock testing are
    preserved (fault-injection + scenario stubs).
  * ❌ Worst-case latency grows (2 attempts inside the 5s deadline) — bounded
    and configurable.
  * ❌ Breaker/retry state is per instance (same single-node posture as
    ADR-001).
* **Alternatives considered**: Spring `RetryTemplate` (retry but no breaker, a
  second framework), Feign + retryer (client rewrite for no gain), hand-rolled
  counters (reinvents a well-tested library), fail-closed `503` (violates
  FR-105/A-010), retrying `4xx` (client errors are deterministic).
