package com.example.flightapi.repository;

import com.example.flightapi.domain.Flight;

import java.time.Instant;

/**
 * Parsed, validated search criteria (FR-005): {@code null} means "filter not
 * supplied". Codes and airline are already normalised (trimmed, upper case for
 * codes — A-007); date-times are already UTC {@link Instant}s.
 *
 * <p>Besides driving the JPA query, {@link #matches(Flight)} applies the same
 * predicates in-process to CrazySupplier results (FR-104), keeping AND
 * semantics identical across both sources.</p>
 */
public record SearchCriteria(
		String origin,
		String destination,
		String airline,
		Instant departureFrom,
		Instant departureTo,
		Instant arrivalFrom,
		Instant arrivalTo) {

	/** In-process evaluation used for supplier offers (FR-104). */
	public boolean matches(Flight flight) {
		if (airline != null && !airline.equalsIgnoreCase(flight.getAirline())) {
			return false;
		}
		if (departureFrom != null && flight.getDepartureTime().isBefore(departureFrom)) {
			return false;
		}
		if (departureTo != null && flight.getDepartureTime().isAfter(departureTo)) {
			return false;
		}
		if (arrivalFrom != null && flight.getArrivalTime().isBefore(arrivalFrom)) {
			return false;
		}
		if (arrivalTo != null && flight.getArrivalTime().isAfter(arrivalTo)) {
			return false;
		}
		return true;
	}
}
