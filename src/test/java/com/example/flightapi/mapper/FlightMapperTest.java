package com.example.flightapi.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.flightapi.domain.Flight;
import com.example.flightapi.web.dto.FlightRequest;
import com.example.flightapi.web.dto.FlightResponse;

/**
 * FR-001/FR-003 mapping: {@code Flight} ⇄ {@code FlightResponse} and the full
 * replacement of an entity from a validated {@code FlightRequest} (A-007 code
 * normalisation).
 */
class FlightMapperTest {

	private final FlightMapper mapper = new FlightMapper();

	private static Flight sampleFlight() {
		return new Flight(7L, "Iberia", "Amadeus", new BigDecimal("243.50"), "MAD", "LHR",
				Instant.parse("2027-06-01T07:30:00Z"), Instant.parse("2027-06-01T09:00:00Z"));
	}

	@Test
	@DisplayName("toResponse copies every field unchanged")
	void toResponseCopiesAllFields() {
		FlightResponse response = mapper.toResponse(sampleFlight());

		assertThat(response.id()).isEqualTo(7L);
		assertThat(response.airline()).isEqualTo("Iberia");
		assertThat(response.supplier()).isEqualTo("Amadeus");
		assertThat(response.fare()).isEqualByComparingTo("243.50");
		assertThat(response.departureAirport()).isEqualTo("MAD");
		assertThat(response.destinationAirport()).isEqualTo("LHR");
		assertThat(response.departureTime()).isEqualTo(Instant.parse("2027-06-01T07:30:00Z"));
		assertThat(response.arrivalTime()).isEqualTo(Instant.parse("2027-06-01T09:00:00Z"));
	}

	@Test
	@DisplayName("FR-003: updateEntity fully replaces the entity and normalises codes")
	void updateEntityReplacesAllFields() {
		Flight flight = sampleFlight();
		FlightRequest request = new FlightRequest("Vueling", "Fareport", new BigDecimal("99.99"),
				"bcn", "cdg", "2027-07-10T05:00:00Z", "2027-07-10T07:00:00Z");

		mapper.updateEntity(flight, request,
				Instant.parse("2027-07-10T05:00:00Z"), Instant.parse("2027-07-10T07:00:00Z"));

		assertThat(flight.getAirline()).isEqualTo("Vueling");
		assertThat(flight.getSupplier()).isEqualTo("Fareport");
		assertThat(flight.getFare()).isEqualByComparingTo("99.99");
		assertThat(flight.getDepartureAirport()).isEqualTo("BCN"); // A-007
		assertThat(flight.getDestinationAirport()).isEqualTo("CDG");
		assertThat(flight.getDepartureTime()).isEqualTo(Instant.parse("2027-07-10T05:00:00Z"));
		assertThat(flight.getArrivalTime()).isEqualTo(Instant.parse("2027-07-10T07:00:00Z"));
		assertThat(flight.getId()).isEqualTo(7L); // id is never touched
	}
}
