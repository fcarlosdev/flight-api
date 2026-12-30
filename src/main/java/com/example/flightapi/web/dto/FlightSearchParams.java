package com.example.flightapi.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Raw (unparsed) query parameters of {@code GET /api/v1/flights} — all
 * optional (FR-005). Parsing and validation happen in
 * {@link com.example.flightapi.service.FlightSearchService} (FR-007f).
 */
@Schema(description = "Optional search filters, combined with AND semantics")
public record FlightSearchParams(
		@Schema(type = "string", description = "Departure airport code (3 letters, case-insensitive)", example = "MAD")
		String origin,
		@Schema(type = "string", description = "Destination airport code (3 letters, case-insensitive)", example = "LHR")
		String destination,
		@Schema(type = "string", description = "Airline name, exact match, case-insensitive", example = "Iberia")
		String airline,
		@Schema(type = "string", format = "date-time", description = "Lower bound (inclusive) for departureTime, ISO_DATE_TIME UTC", example = "2027-06-01T00:00:00Z")
		String departureFrom,
		@Schema(type = "string", format = "date-time", description = "Upper bound (inclusive) for departureTime, ISO_DATE_TIME UTC", example = "2027-06-02T00:00:00Z")
		String departureTo,
		@Schema(type = "string", format = "date-time", description = "Lower bound (inclusive) for arrivalTime, ISO_DATE_TIME UTC", example = "2027-06-01T00:00:00Z")
		String arrivalFrom,
		@Schema(type = "string", format = "date-time", description = "Upper bound (inclusive) for arrivalTime, ISO_DATE_TIME UTC", example = "2027-06-02T00:00:00Z")
		String arrivalTo) {
}
