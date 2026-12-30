# ADR-007: Cross-source de-duplication — tolerant match key, own record wins

* **Status**: Proposed (2026-12-30) — planned as roadmap task T-3
* **Context**: FR-109/A-012 keep every duplicate: the same flight offered by
  the own database **and** by CrazySupplier appears twice in one response,
  which callers experience as a glitch. Exact-match dedup is unreliable
  because supplier timestamps pass through CET wall-clock conversion (A-002)
  and can differ from the stored UTC values by minutes.
* **Decision** (planned, FR-112):
  * A supplier offer is dropped when an **own** record matches it on all of:
    `airline` (case-insensitive) + `departureAirport` + `destinationAirport` +
    `departureTime` within **±10 min** + `arrivalTime` within **±10 min**.
  * **Own record wins** — it carries the persisted `id` (FR-106) and is the
    system of record. Only cross-source duplicates collapse: own-vs-own rows
    are never deduplicated (they are distinct records, FR-002), and
    supplier-vs-supplier cannot occur (one supplier call per search).
  * Runs after merge + in-process filters and **before sort and pagination**,
    so T-4's `totalElements` counts unique flights. Toggle
    `app.search.dedup.enabled` (default `true`); tolerance
    `app.search.dedup.time-tolerance` (default `PT10M`).
* **Consequences**:
  * ✅ Deterministic winner, ids preserved, tolerance absorbs CET→UTC rounding.
  * ✅ Page totals (T-4) count unique flights; toggle allows A/B testing and
    rollback.
  * ❌ Two genuinely different flights on the same route/airline within ±10 min
    collapse — acceptably rare, and the tolerance is configurable.
  * ❌ Supersedes FR-109: the `duplicatesAreKept` test/matrix row is replaced.
* **Alternatives considered**: exact-timestamp match (misses duplicates created
  by time-zone rounding), keep-cheaper-fare (a supplier offer can shadow the
  persisted record and prices become flaky), supplier-wins (loses ids),
  fuzzy/ML-style matching (no justified complexity for exactly two sources).
