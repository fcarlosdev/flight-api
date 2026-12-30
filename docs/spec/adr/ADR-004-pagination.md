# ADR-004: Search pagination — envelope response, sliced after merge+dedup

* **Status**: Proposed (2026-12-30) — planned as roadmap task T-4
* **Context**: v1 returns the full result list for `GET /api/v1/flights`
  (A-015). The response grows without bound with data volume and clients
  cannot fetch incrementally. CrazySupplier has no paging API, so any paging
  is necessarily applied to the **merged** set.
* **Decision** (planned):
  * `page` (0-based, default 0) and `size` (default 20, max 100) query
    parameters; invalid values → `400` problem+json (extends FR-007f).
  * The `200` response becomes an **envelope**:
    `{ items, page, size, totalElements, totalPages }`. Breaking ⇒
    `openapi.yaml` `info.version` → **3.0.0** when T-4 ships.
  * Paging is applied **in-process, last**: merge → dedup (FR-112) → sort
    (FR-006) → slice, so `totalElements` reflects the de-duplicated merged set
    and page boundaries are stable and disjoint.
  * Page beyond the last returns `200` with empty `items` (not `404`).
* **Consequences**:
  * ✅ Self-describing response: totals and navigation in-band, one shape for
    own-only and combined searches.
  * ✅ Testable with plain MockMvc assertions; contract test picks the new
    params up automatically.
  * ❌ Breaking for consumers of the bare array — mitigated: no consumers
    exist yet; the major version bump makes the break explicit.
  * ❌ The whole result set is materialised per request — acceptable while H2
    is in-memory and bounded (ADR-001); DB-level `OFFSET/FETCH` comes with the
    persistent-RDBMS migration.
* **Alternatives considered**: bare array + `X-Total-Count`/RFC 8288 `Link`
  headers (non-breaking, but navigation lives out-of-band); opt-in envelope
  only when `page`/`size` are present (two response shapes for one operation);
  returning Spring's `Page<T>` directly (leaks Spring's page model and its
  unstable JSON field names).
