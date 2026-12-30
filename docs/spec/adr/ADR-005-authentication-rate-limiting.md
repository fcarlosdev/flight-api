# ADR-005: Authentication + rate limiting — API keys via Spring Security, resilience4j RateLimiter

* **Status**: Proposed (2026-12-30) — planned as roadmap task T-1
* **Context**: A-016 put authentication and rate limiting out of scope for v1.
  The service should be production-ready, calls an expensive external supplier,
  and has **no identity provider** available (challenge context). Limits must
  be enforceable per caller and report through the RFC 9457 error model.
* **Decision** (planned):
  * **API-key authentication**: static keys in configuration
    (`security.api-keys`, list — NFR-003), presented in the `X-API-Key`
    header; a **stateless Spring Security filter chain** (no sessions, CSRF
    disabled) rejects missing/unknown keys with `401` problem+json.
    `security.enabled=false` is an explicit bypass for local dev and tests.
  * **Rate limiting**: resilience4j `RateLimiter` — the same dependency family
    already chosen for T-2 — keyed by API key (client IP before
    authentication), with a stricter bucket for search than for CRUD.
    Over limit → `429` problem+json + `Retry-After` +
    `X-RateLimit-Limit`/`X-RateLimit-Remaining`.
* **Consequences**:
  * ✅ No IdP needed; keys are plain configuration; Swagger UI can send the
    header interactively.
  * ✅ One resilience dependency covers T-1 and T-2; stateless filtering scales
    horizontally, though counters are per instance — same single-node posture
    as the in-memory H2 (ADR-001).
  * ❌ Plaintext keys in config files are a secret-management compromise —
    acceptable for this iteration; hashed keys / a vault later.
  * ❌ Per-instance counters are wrong behind a load balancer without a shared
    store (documented; out of scope until the DB is persistent).
* **Alternatives considered**: hand-rolled `OncePerRequestFilter` without
  Spring Security (no clean path to JWT later, security logic owned by app
  code); JWT / OAuth2 resource server (requires an issuer the challenge does
  not have); Bucket4j (a second resilience library for no gain); gateway-level
  limiting (no gateway in scope).
