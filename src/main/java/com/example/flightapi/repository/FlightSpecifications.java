package com.example.flightapi.repository;

import com.example.flightapi.domain.Flight;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic filters for {@code GET /api/v1/flights} (FR-005), composed with AND
 * semantics via {@link Specification#allOf(Iterable)}.
 */
public final class FlightSpecifications {

	private FlightSpecifications() {
	}

	public static Specification<Flight> from(SearchCriteria criteria) {
		List<Specification<Flight>> specs = new ArrayList<>();

		if (criteria.origin() != null) {
			specs.add(equalIgnoreCase("departureAirport", criteria.origin()));
		}
		if (criteria.destination() != null) {
			specs.add(equalIgnoreCase("destinationAirport", criteria.destination()));
		}
		if (criteria.airline() != null) {
			specs.add(equalIgnoreCase("airline", criteria.airline()));
		}
		if (criteria.departureFrom() != null) {
			specs.add(atOrAfter("departureTime", criteria.departureFrom()));
		}
		if (criteria.departureTo() != null) {
			specs.add(atOrBefore("departureTime", criteria.departureTo()));
		}
		if (criteria.arrivalFrom() != null) {
			specs.add(atOrAfter("arrivalTime", criteria.arrivalFrom()));
		}
		if (criteria.arrivalTo() != null) {
			specs.add(atOrBefore("arrivalTime", criteria.arrivalTo()));
		}

		return Specification.allOf(specs);
	}

	private static Specification<Flight> equalIgnoreCase(String attribute, String value) {
		// Codes/airlines are normalised to upper case already (A-007), but the
		// stored value keeps its original case for own records, so compare upper-cased.
		return (root, query, cb) -> cb.equal(cb.upper(root.get(attribute)), value.toUpperCase(java.util.Locale.ROOT));
	}

	private static Specification<Flight> atOrAfter(String attribute, Instant value) {
		return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get(attribute), value);
	}

	private static Specification<Flight> atOrBefore(String attribute, Instant value) {
		return (root, query, cb) -> cb.lessThanOrEqualTo(root.get(attribute), value);
	}
}
