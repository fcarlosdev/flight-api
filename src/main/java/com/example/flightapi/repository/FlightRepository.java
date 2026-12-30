package com.example.flightapi.repository;

import com.example.flightapi.domain.Flight;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Persistence boundary for own flights (ADR-001): all dynamic filtering is
 * expressed through {@link FlightSpecifications} instead of string-built JPQL.
 */
public interface FlightRepository extends JpaRepository<Flight, Long>, JpaSpecificationExecutor<Flight> {
}
