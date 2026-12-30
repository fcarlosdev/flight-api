package com.example.flightapi.web;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.flightapi.mapper.FlightMapper;
import com.example.flightapi.service.FlightSearchService;
import com.example.flightapi.service.FlightService;
import com.example.flightapi.web.dto.FlightRequest;
import com.example.flightapi.web.dto.FlightResponse;
import com.example.flightapi.web.dto.FlightSearchParams;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * REST entry point for Step 1 (CRUD, FR-001..FR-004) and the combined search
 * (FR-005, FR-100). Validation and error mapping happen in the services /
 * {@link com.example.flightapi.web.error.GlobalExceptionHandler}.
 */
@RestController
@RequestMapping("/api/v1/flights")
@Tag(name = "Flights", description = "Flight CRUD and search")
public class FlightController {

	private final FlightService flightService;

	private final FlightSearchService flightSearchService;

	private final FlightMapper mapper;

	public FlightController(FlightService flightService, FlightSearchService flightSearchService, FlightMapper mapper) {
		this.flightService = flightService;
		this.flightSearchService = flightSearchService;
		this.mapper = mapper;
	}

	@PostMapping
	@Operation(operationId = "createFlight", summary = "Create a flight", description = "Persists a flight and returns it with a Location header (FR-001).")
	@ApiResponse(responseCode = "201", description = "Created")
	@ApiResponse(responseCode = "400", description = "Validation failed (FR-007)")
	public ResponseEntity<FlightResponse> create(@Valid @RequestBody FlightRequest request) {
		FlightResponse created = mapper.toResponse(flightService.create(request));
		return ResponseEntity.created(URI.create("/api/v1/flights/" + created.id())).body(created);
	}

	@GetMapping("/{id}")
	@Operation(operationId = "getFlightById", summary = "Get a flight", description = "Returns the flight or 404 (FR-002).")
	@ApiResponse(responseCode = "200", description = "Found")
	@ApiResponse(responseCode = "404", description = "Unknown id")
	@ApiResponse(responseCode = "400", description = "Malformed path variable (FR-007f)")
	public FlightResponse get(@PathVariable long id) {
		return mapper.toResponse(flightService.get(id));
	}

	@PutMapping("/{id}")
	@Operation(operationId = "updateFlight", summary = "Replace a flight", description = "Full replacement of the record (FR-003).")
	@ApiResponse(responseCode = "200", description = "Updated")
	@ApiResponse(responseCode = "400", description = "Validation failed (FR-007)")
	@ApiResponse(responseCode = "404", description = "Unknown id")
	public FlightResponse replace(@PathVariable long id, @Valid @RequestBody FlightRequest request) {
		return mapper.toResponse(flightService.update(id, request));
	}

	@DeleteMapping("/{id}")
	@Operation(operationId = "deleteFlight", summary = "Delete a flight", description = "Deletes the flight (FR-004).")
	@ApiResponse(responseCode = "204", description = "Deleted")
	@ApiResponse(responseCode = "404", description = "Unknown id")
	public ResponseEntity<Void> delete(@PathVariable long id) {
		flightService.delete(id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping
	@Operation(operationId = "searchFlights", summary = "Search flights",
			description = "AND-combined filters over own flights plus CrazySupplier offers when both "
					+ "origin and destination are given (FR-005, FR-100); sorted by departureTime, then airline (FR-006).")
	@ApiResponse(responseCode = "200", description = "Matching flights (own + CrazySupplier)")
	@ApiResponse(responseCode = "400", description = "Invalid search parameter (FR-007f)")
	public List<FlightResponse> search(
			@Parameter(description = "Departure airport code (3 letters, case-insensitive)")
			@RequestParam(required = false) String origin,
			@Parameter(description = "Destination airport code (3 letters, case-insensitive)")
			@RequestParam(required = false) String destination,
			@Parameter(description = "Airline name, exact match, case-insensitive")
			@RequestParam(required = false) String airline,
			@Parameter(description = "Lower bound (inclusive) for departureTime, ISO_DATE_TIME UTC")
			@RequestParam(required = false) String departureFrom,
			@Parameter(description = "Upper bound (inclusive) for departureTime, ISO_DATE_TIME UTC")
			@RequestParam(required = false) String departureTo,
			@Parameter(description = "Lower bound (inclusive) for arrivalTime, ISO_DATE_TIME UTC")
			@RequestParam(required = false) String arrivalFrom,
			@Parameter(description = "Upper bound (inclusive) for arrivalTime, ISO_DATE_TIME UTC")
			@RequestParam(required = false) String arrivalTo) {
		FlightSearchParams params = new FlightSearchParams(origin, destination, airline, departureFrom, departureTo,
				arrivalFrom, arrivalTo);
		return flightSearchService.search(params).stream().map(mapper::toResponse).toList();
	}
}
