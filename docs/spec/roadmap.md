# Roadmap — planned (v2) work

Four initiatives were **out of scope for v1** (assumptions A-011, A-012,
A-015, A-016). They are *specified* here — draft requirement IDs, acceptance
criteria, contract deltas, pitfalls — but **not implemented**: the code,
`openapi.yaml` and the traceability matrix are deliberately untouched, so
`./mvnw verify` stays green.

## Working the roadmap — one task per session/PR

Each initiative is a **separate task (T-1 … T-4)**, designed to be implemented
in isolation so a single session consumes only what it needs:

* a task session reads **its own section below** plus the documents it touches
  (`requirements.md`, the §9 rows of `design.md`, one ADR) — never the whole
  spec set;
* tasks with no dependency may be run in any order, but **never bundle two
  tasks in one run** — smaller tasks finish faster and are easier to review;
* a task ends when the shared checklist is green — no drive-by changes, no
  other task's IDs.

### Shared definition of done (every task)

1. **Requirements**: the draft ID moves from `requirements.md` §6 into the
   implemented sections; `requirements.md` version bumped (1.1 → next minor);
   supersedes/amends notes applied (e.g. FR-109 rewritten when T-3 ships).
2. **Contract**: the task's delta is applied to `openapi.yaml` and
   `info.version` bumps one minor — except **T-4, which sets `3.0.0`**
   (breaking envelope). Apply the delta **after** the code/annotations exist:
   `OpenApiContractTest` requires the live docs ⊇ contract.
3. **Design**: the task's `design.md` §9 subsection is promoted into the main
   sections (§2 components, §5 errors, §6 config, §8 tests); §9 keeps only the
   remaining planned tasks.
4. **Tests**: the tests listed for the task exist and pass; `./mvnw verify`
   fully green and still offline (NFR-005).
5. **Traceability**: `docs/spec/README.md` matrix gains the task's rows; its
   `PLANNED` entry disappears.
6. **Assumptions**: the annotation flips from "planned as …" to
   "superseded by … (implemented in T-x)".
7. **ADR**: the task's ADR changes `Status: Proposed` → `Accepted (date)`.
8. **READMEs**: root `README.md` roadmap table is updated (shipped row marked
   done, test count refreshed).

## Task overview

| Task | Initiative | Draft IDs | Depends on | Status |
|---|---|---|---|---|
| **T-1** | Authentication + rate limiting | NFR-008, NFR-009 | — | Planned |
| **T-2** | Supplier retries + circuit breaker | FR-110, FR-111 | — | Planned |
| **T-3** | De-duplication (supplier vs own) | FR-112 | — | Planned |
| **T-4** | Pagination (envelope response) | FR-010 | **T-3** | Planned |

Recommended order T-1 → T-2 → T-3 → T-4: auth first (the API key also keys
the rate limiter), pagination last — it is the only breaking change **and**
its totals must count de-duplicated results, hence the T-3 dependency.

---

## T-1 — Authentication + rate limiting · `NFR-008` · `NFR-009` · [ADR-005](adr/ADR-005-authentication-rate-limiting.md)

**Goal.** Every `/api/v1/**` call presents an API key, and every caller has a
rate budget; both failures use the RFC 9457 error model.

**Acceptance criteria**

* Missing or unknown `X-API-Key` → `401` `application/problem+json`
  (`type: …/unauthorized`); valid key → behaviour unchanged.
* Keys are configuration (`security.api-keys`, list — NFR-003);
  `security.enabled=false` is an explicit bypass for local dev and tests.
* Rate limiting with resilience4j `RateLimiter`, keyed by API key (client IP
  before authentication); the **search bucket is stricter** than the
  create/update/delete bucket. Over limit → `429` problem+json with
  `Retry-After` and `X-RateLimit-Limit` / `X-RateLimit-Remaining`.
* Security chain is stateless (no sessions, CSRF off). Documentation endpoints
  (`/v3/api-docs`, `/swagger-ui/**`) are exempt from auth and rate limiting —
  they expose no data.

**Contract delta** (apply after the code exists)

* `components.securitySchemes.ApiKeyAuth` (`type: apiKey, in: header,
  name: X-API-Key`) + global `security: [{ ApiKeyAuth: [] }]`.
* `401` and `429` responses on every operation — declare them per operation
  (`@ApiResponse`) or springdoc will not emit them and the contract test fails.
* `info.version` → `2.1.0`.

**Components / config / tests** → `design.md` §9.2–§9.5, rows *T-1*.

**Pitfalls**

* Keep `security.enabled=false` in `src/test/resources/application.yml` so the
  existing 56 tests stay keyless; the two new test classes opt in explicitly
  (`@SpringBootTest(properties=…)` + a known key via `@DynamicPropertySource`).
* Verify the Spring Security filter-chain DSL on Boot 4.2.1 before coding
  (Boot 4 moved security config APIs); fall back to a `SecurityFilterChain`
  bean if the DSL differs.
* Rate-limit counters are in-memory per instance — acceptable for the same
  single-node posture as ADR-001; documented in ADR-005.

---

## T-2 — Supplier retries + circuit breaker · `FR-110` · `FR-111` · [ADR-006](adr/ADR-006-supplier-resilience.md)

**Goal.** Transient CrazySupplier failures stop leaking into responses, and a
hard-down supplier stops consuming the latency budget of every search — while
FR-105 fail-open stays exactly as it is.

**Acceptance criteria**

* **Retry**: max 2 attempts, exponential backoff with jitter (base 200ms, cap
  1s); retried only on connect failure, timeout, IO error or `5xx` — **never**
  on `4xx` or malformed-body mapping failures.
* **Overall deadline** caps the whole decorated call
  (`crazy-supplier.overall-deadline`, default 5s), so a retry can never push
  search latency past an explicit bound.
* **Circuit breaker**: sliding window 10, 50% failure threshold, slow-call
  threshold 3s, open 10s, 3 half-open probes. While **OPEN** the supplier is
  not called at all; search returns own data + `WARN` (FR-105 unchanged).
* `X-Supplier-Status` header on search `200`: `closed` (supplier ok) |
  `degraded` (attempted, failed) | `open` (breaker open, skipped) |
  `disabled` (FR-107 toggle).
* `requirements.md` FR-108 is amended ("single attempt, no retries" →
  "bounded attempts under an overall deadline").

**Contract delta** (apply after the code exists)

* `X-Supplier-Status` response header on `GET /api/v1/flights` `200` (enum
  above; declare via `@Operation(headers=…)`).
* `info.version` → next minor.

**Components / config / tests** → `design.md` §9.2–§9.5, rows *T-2*.

**Pitfalls**

* Check that the resilience4j Spring Boot starter supports Boot 4.2.1; if not,
  wire `Retry` / `CircuitBreaker` from `resilience4j-core` directly (the starter
  is convenience only).
* After retries are exhausted the client still returns `List.of()` and never
  throws — `CrazySupplierClientTest.onHttpErrorReturnsEmpty` /
  `onTimeoutReturnsEmpty` and `supplierDownStillReturnsOwnFlights` must stay
  green unchanged.
* NFR-006: breaker-open is logged at `WARN` without a stack trace.
* Shrink retry waits in test properties (~10ms) so the suite stays fast.

---

## T-3 — De-duplication (supplier vs own) · `FR-112` · [ADR-007](adr/ADR-007-deduplication.md)

**Goal.** The same flight offered by both sources appears **once**, and the
own record (with its `id`) wins.

**Acceptance criteria** — full rule in ADR-007

* A supplier offer is dropped iff an own record matches: `airline`
  (case-insensitive) + `departureAirport` + `destinationAirport` +
  `departureTime` within **±10 min** + `arrivalTime` within **±10 min**.
* Only **cross-source** duplicates collapse: own-vs-own rows are never touched
  (they are distinct records, FR-002), supplier-vs-supplier cannot occur
  (single call per search).
* Pipeline position: after merge + in-process filters, **before sort** — and
  therefore before T-4's slice, so page totals are correct.
* Toggle `app.search.dedup.enabled` (default `true`), tolerance
  `app.search.dedup.time-tolerance` (default `PT10M`).
* **FR-109 is superseded**: rewrite its text to reference FR-112, replace the
  `duplicatesAreKept` matrix row/test, flip A-012.

**Contract delta** (apply after the code exists)

* Search `description`: document de-duplication (FR-112), drop the FR-109
  claim. Response schema unchanged.
* `info.version` → next minor.

**Components / config / tests** → `design.md` §9.2–§9.5, rows *T-3*.

**Pitfalls**

* Dedup must run before sort/slice — T-4's `totalElements` assertion is the
  guard; if T-4 is implemented first its totals will be wrong (hence the
  dependency).
* Airport codes are already upper-cased (A-007); airline comparison must be
  case-insensitive.

---

## T-4 — Pagination · `FR-010` · [ADR-004](adr/ADR-004-pagination.md) · **depends on T-3**

**Goal.** `GET /api/v1/flights` returns a bounded, navigable page instead of
the full merged list.

**Acceptance criteria**

* `page` (integer ≥ 0, default 0) and `size` (integer 1–100, default 20);
  invalid values → `400` problem+json (FR-007f extended with `page`/`size`).
* `200` body becomes the envelope
  `{ items, page, size, totalElements, totalPages }` — **breaking**:
  `info.version` → **3.0.0**.
* FR-006 ordering applies to the full de-duplicated set **before** slicing;
  consecutive pages are stable and disjoint; `totalElements` counts the
  post-dedup merged set (T-3 dependency).
* Page beyond the last → `200` with empty `items` (not `404`).
* The supplier API has no paging: its full result set is fetched per request
  and sliced in-process — a documented limitation (ADR-004).

**Contract delta** (apply after the code exists)

* Add `page`/`size` query parameters; replace the array `200` schema with
  `FlightPage` (`items: [Flight]`, `page`, `size`, `totalElements`,
  `totalPages`); `info.version` → `3.0.0`.
* `OpenApiContractTest.searchExposesContractParameters` picks the new params
  up automatically via `containsAll`.

**Components / config / tests** → `design.md` §9.2–§9.5, rows *T-4*.

**Pitfalls**

* **Largest task**: it changes the response shape every existing search test
  asserts — grep the suite for bare-array assertions (`jsonPath("$.*`,
  `$.length()`) in `FlightSearchIntegrationTest`,
  `CrazySupplierSearchIntegrationTest`, `FlightValidationTest` and update them
  in the same task. This blast radius is exactly why T-4 is its own session.
* Apply the contract delta last (contract ⊆ live docs rule).
