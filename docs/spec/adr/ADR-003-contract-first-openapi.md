# ADR-003: Contract-first OpenAPI with a parity test

* **Status**: Accepted (2026-12-30)
* **Context**: The API must be documented with OpenAPI (challenge requirement),
  and the team works spec-driven: the spec must be the **source of truth**, not
  a document that drifts away from the code.
* **Decision**:
  * `docs/spec/openapi.yaml` (OpenAPI 3.1) is written **first** and reviewed as
    the contract; implementation follows it.
  * Runtime documentation is generated from code annotations via
    **springdoc-openapi** at `/v3/api-docs` (Swagger UI at `/swagger-ui.html`),
    giving developers live, try-it-out docs.
  * An **`OpenApiContractTest`** loads both documents and asserts that every
    path/operation (and the main schemas) of the static contract exists in the
    generated docs — the build fails if implementation and spec drift apart.
* **Consequences**:
  * ✅ Spec is reviewable before code; live docs never go stale (enforced).
  * ✅ Two audiences served: humans reviewing YAML, tools consuming `/v3/api-docs`.
  * ❌ Parity is asserted structurally (paths/operations/schemas), not
    field-by-field — full JSON-Schema diffing is deliberately out of scope.
  * ❌ Some duplication between annotations and YAML; the parity test is the
    safety net.
* **Alternatives considered**: serve the static YAML only (no live annotations,
  Swagger UI would not match runtime beans), code-first only (spec would be an
  afterthought — violates spec-driven development), OpenAPI generator from YAML
  (generates DTOs/controllers, less idiomatic Spring and harder to keep
  hand-written services).
