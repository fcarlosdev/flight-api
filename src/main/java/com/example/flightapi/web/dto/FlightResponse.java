package com.example.flightapi.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Flight as returned by the API (FR-001..FR-004, FR-100..FR-106).
 *
 * <p>{@code id} is {@code null} for CrazySupplier offers merged into search
 * results — they are never persisted (FR-106). Times are ISO-8601 UTC.</p>
 */
@Schema(description = "A flight as returned by the API")
public record FlightResponse(
		@Schema(description = "Present for own flights; null for CrazySupplier offers", example = "1")
		Long id,
		@Schema(example = "Iberia")
		String airline,
		@Schema(description = "Data source — CrazySupplier for external offers", example = "CrazySupplier")
		String supplier,
		@Schema(example = "243.50")
		BigDecimal fare,
		@Schema(example = "MAD")
		String departureAirport,
		@Schema(example = "LHR")
		String destinationAirport,
		@Schema(type = "string", format = "date-time", example = "2027-06-01T07:30:00Z")
		Instant departureTime,
		@Schema(type = "string", format = "date-time", example = "2027-06-01T09:00:00Z")
		Instant arrivalTime) {
}
