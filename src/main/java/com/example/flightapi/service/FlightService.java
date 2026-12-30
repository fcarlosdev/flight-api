package com.example.flightapi.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.flightapi.domain.Flight;
import com.example.flightapi.mapper.FlightMapper;
import com.example.flightapi.repository.FlightRepository;
import com.example.flightapi.repository.SearchCriteria;
import com.example.flightapi.support.IsoDateTime;
import com.example.flightapi.web.dto.FlightRequest;
import com.example.flightapi.web.error.FlightNotFoundException;
import com.example.flightapi.web.error.InvalidFieldException;

import java.time.format.DateTimeParseException;

/**
 * CRUD + validation for own flights (FR-001 … FR-004, FR-007) and the
 * own-database side of search (FR-005).
 *
 * <p>Business validation of the payload happens here (after bean validation in
 * the controller): date-times are parsed strictly as {@code ISO_DATE_TIME} in
 * UTC (FR-007d, A-006) and {@code arrivalTime} must be strictly after
 * {@code departureTime} (FR-007e).</p>
 */
@Service
public class FlightService {

	private final FlightRepository repository;

	private final FlightMapper mapper;

	public FlightService(FlightRepository repository, FlightMapper mapper) {
		this.repository = repository;
		this.mapper = mapper;
	}

	@Transactional
	public Flight create(FlightRequest request) {
		Instant departureTime = parseDeparture(request);
		Instant arrivalTime = parseArrival(request, departureTime);
		Flight flight = new Flight();
		mapper.updateEntity(flight, request, departureTime, arrivalTime);
		return repository.save(flight);
	}

	@Transactional(readOnly = true)
	public Flight get(long id) {
		return repository.findById(id).orElseThrow(() -> new FlightNotFoundException(id));
	}

	@Transactional
	public Flight update(long id, FlightRequest request) {
		Flight flight = get(id);
		Instant departureTime = parseDeparture(request);
		Instant arrivalTime = parseArrival(request, departureTime);
		mapper.updateEntity(flight, request, departureTime, arrivalTime);
		return repository.save(flight);
	}

	@Transactional
	public void delete(long id) {
		if (!repository.existsById(id)) {
			throw new FlightNotFoundException(id);
		}
		repository.deleteById(id);
	}

	/** Own-database side of FR-005; ordering is applied by the search service. */
	@Transactional(readOnly = true)
	public java.util.List<Flight> searchOwn(SearchCriteria criteria) {
		return repository.findAll(com.example.flightapi.repository.FlightSpecifications.from(criteria));
	}

	private Instant parseDeparture(FlightRequest request) {
		return parseTime("departureTime", request.departureTime());
	}

	private Instant parseArrival(FlightRequest request, Instant departureTime) {
		Instant arrivalTime = parseTime("arrivalTime", request.arrivalTime());
		if (!arrivalTime.isAfter(departureTime)) {
			throw new InvalidFieldException("arrivalTime", "must be after departureTime");
		}
		return arrivalTime;
	}

	private Instant parseTime(String field, String value) {
		try {
			return IsoDateTime.parseUtc(value);
		}
		catch (DateTimeParseException ex) {
			throw new InvalidFieldException(field, "must be a valid ISO_DATE_TIME in UTC, e.g. 2027-06-01T07:30:00Z");
		}
	}
}
