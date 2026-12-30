# ADR-001: H2 in-memory database behind Spring Data JPA

* **Status**: Accepted (2026-12-30)
* **Context**: The challenge requires an in-memory database for now ("for now an
  in-memory database"), while the application must be "almost ready for
  production" — i.e. the persistence choice must be replaceable later.
* **Decision**: Use **H2 in `MEM` mode** (`jdbc:h2:mem:flightdb`) accessed
  through **Spring Data JPA (Hibernate)** with `ddl-auto=create-drop`. All
  persistence access is confined to `FlightRepository`; services depend on the
  repository interface, never on H2.
* **Consequences**:
  * ✅ Zero external infrastructure; schema recreated on boot; fast tests.
  * ✅ Swapping to PostgreSQL/MySQL later = replace the datasource dependency +
    add Flyway migrations; domain/services/controllers stay untouched.
  * ❌ Data is lost on restart (accepted for this iteration).
  * ❌ `create-drop` is not a migration strategy — Flyway/Liquibase is required
    before a persistent database is introduced.
* **Alternatives considered**: in-memory collections (no SQL/dynamic filtering
  for free, would hand-roll specifications), Testcontainers (overkill for the
  in-memory requirement, needs Docker at runtime).
