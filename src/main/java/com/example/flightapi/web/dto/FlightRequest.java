package com.example.flightapi.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Payload for create (POST) and full update (PUT) — FR-001, FR-003, FR-007.
 *
 * <p>Date-times are carried as raw {@code ISO_DATE_TIME} strings so that
 * parsing (and its error message, FR-007d) is controlled by
 * {@link com.example.flightapi.support.IsoDateTime#parseUtc}: a missing
 * offset is read as UTC (A-006).</p>
 */
@Schema(description = "Payload for create (POST) and full update (PUT)")
public record FlightRequest(
		@Schema(description = "Airline name", example = "Iberia")
		@NotBlank(message = "must not be blank")
		@Size(max = 100, message = "must be at most 100 characters")
		String airline,

		@Schema(description = "Supplier providing the data", example = "Amadeus")
		@NotBlank(message = "must not be blank")
		@Size(max = 100, message = "must be at most 100 characters")
		String supplier,

		@Schema(description = "Total price, tax included, max 2 decimals", example = "243.50")
		@NotNull(message = "must not be null")
		@DecimalMin(value = "0", message = "must be greater than or equal to 0")
		@Digits(integer = 10, fraction = 2, message = "must have at most 2 decimal places")
		BigDecimal fare,

		@Schema(description = "Departure airport code (3 letters)", example = "MAD")
		@NotBlank(message = "must not be blank")
		@Pattern(regexp = "^[A-Za-z]{3}$", message = "must be a 3-letter airport code")
		String departureAirport,

		@Schema(description = "Destination airport code (3 letters)", example = "LHR")
		@NotBlank(message = "must not be blank")
		@Pattern(regexp = "^[A-Za-z]{3}$", message = "must be a 3-letter airport code")
		String destinationAirport,

		@Schema(type = "string", format = "date-time", description = "ISO_DATE_TIME, UTC", example = "2027-06-01T07:30:00Z")
		@NotNull(message = "must not be null")
		String departureTime,

		@Schema(type = "string", format = "date-time", description = "ISO_DATE_TIME, UTC; must be after departureTime", example = "2027-06-01T09:00:00Z")
		@NotNull(message = "must not be null")
		String arrivalTime) {
}
