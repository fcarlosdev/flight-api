package com.example.flightapi.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.flightapi.client.CrazySupplierClient;
import com.example.flightapi.client.CrazySupplierOffer;
import com.example.flightapi.client.CrazySupplierRequest;
import com.example.flightapi.config.CrazySupplierProperties;
import com.example.flightapi.domain.Flight;
import com.example.flightapi.mapper.FlightMapper;
import com.example.flightapi.repository.SearchCriteria;
import com.example.flightapi.support.IsoDateTime;
import com.example.flightapi.web.dto.FlightSearchParams;
import com.example.flightapi.web.error.InvalidFieldException;

/**
 * Orchestrates search across both sources (FR-100 … FR-109):
 *
 * <ol>
 *   <li>parse + validate query parameters (FR-007f),</li>
 *   <li>query the own database with {@link SearchCriteria} (FR-005),</li>
 *   <li>call CrazySupplier when enabled and both {@code origin} and
 *       {@code destination} are given (FR-100, A-008),</li>
 *   <li>map its offers to flights (FR-102) and apply the remaining filters
 *       in-process (FR-104); failures degrade gracefully (FR-105),</li>
 *   <li>merge without de-duplication (FR-109) and sort by {@code departureTime}
 *       then {@code airline} (FR-006).</li>
 * </ol>
 */
@Service
public class FlightSearchService {

	private static final Logger log = LoggerFactory.getLogger(FlightSearchService.class);

	private static final Comparator<Flight> ORDER = Comparator
			.comparing(Flight::getDepartureTime)
			.thenComparing(Flight::getAirline, Comparator.nullsLast(Comparator.naturalOrder()));

	private final FlightService flightService;

	private final CrazySupplierClient crazySupplierClient;

	private final CrazySupplierProperties properties;

	private final FlightMapper mapper;

	private final Clock clock;

	public FlightSearchService(FlightService flightService, CrazySupplierClient crazySupplierClient,
			CrazySupplierProperties properties, FlightMapper mapper, Clock clock) {
		this.flightService = flightService;
		this.crazySupplierClient = crazySupplierClient;
		this.properties = properties;
		this.mapper = mapper;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<Flight> search(FlightSearchParams params) {
		SearchCriteria criteria = parse(params);

		List<Flight> results = new ArrayList<>(flightService.searchOwn(criteria));

		if (properties.enabled() && criteria.origin() != null && criteria.destination() != null) {
			results.addAll(crazySupplierMatches(criteria));
		}

		results.sort(ORDER);
		return results;
	}

	/** FR-104: map + filter supplier offers in-process. Never throws (FR-105). */
	private List<Flight> crazySupplierMatches(SearchCriteria criteria) {
		CrazySupplierRequest request = supplierRequest(criteria);
		List<CrazySupplierOffer> offers = crazySupplierClient.search(request);

		List<Flight> matches = new ArrayList<>();
		for (CrazySupplierOffer offer : offers) {
			try {
				Flight flight = mapper.toFlight(offer);
				if (criteria.matches(flight)) {
					matches.add(flight);
				}
			}
			catch (RuntimeException ex) {
				// Unexpected offer content: skip it, keep the request alive (FR-105).
				log.warn("Skipping malformed CrazySupplier offer: {}", ex.getMessage());
			}
		}
		return matches;
	}

	/** FR-101 + date derivation table of the spec (A-003, A-004). */
	private CrazySupplierRequest supplierRequest(SearchCriteria criteria) {
		LocalDate outboundDate = (criteria.departureFrom() != null)
				? IsoDateTime.cetDate(criteria.departureFrom())
				: IsoDateTime.cetToday(clock);
		LocalDate inboundDate = (criteria.arrivalFrom() != null)
				? IsoDateTime.cetDate(criteria.arrivalFrom())
				: outboundDate;
		return new CrazySupplierRequest(criteria.origin(), criteria.destination(), outboundDate, inboundDate);
	}

	// ---------------------------------------------------------------- FR-007f

	private SearchCriteria parse(FlightSearchParams params) {
		String origin = parseCode("origin", params.origin());
		String destination = parseCode("destination", params.destination());
		String airline = (params.airline() == null || params.airline().isBlank()) ? null : params.airline().trim();

		Instant departureFrom = parseTime("departureFrom", params.departureFrom());
		Instant departureTo = parseTime("departureTo", params.departureTo());
		Instant arrivalFrom = parseTime("arrivalFrom", params.arrivalFrom());
		Instant arrivalTo = parseTime("arrivalTo", params.arrivalTo());

		if (departureFrom != null && departureTo != null && departureFrom.isAfter(departureTo)) {
			throw new InvalidFieldException("departureFrom", "must be before or equal to departureTo");
		}
		if (arrivalFrom != null && arrivalTo != null && arrivalFrom.isAfter(arrivalTo)) {
			throw new InvalidFieldException("arrivalFrom", "must be before or equal to arrivalTo");
		}

		return new SearchCriteria(origin, destination, airline, departureFrom, departureTo, arrivalFrom, arrivalTo);
	}

	private String parseCode(String field, String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String code = IsoDateTime.normalizeCode(value);
		if (!code.matches("[A-Z]{3}")) {
			throw new InvalidFieldException(field, "must be a 3-letter airport code");
		}
		return code;
	}

	private Instant parseTime(String field, String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return IsoDateTime.parseUtc(value);
		}
		catch (DateTimeParseException ex) {
			throw new InvalidFieldException(field, "must be a valid ISO_DATE_TIME in UTC, e.g. 2027-06-01T07:30:00Z");
		}
	}
}
