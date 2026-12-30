package com.example.flightapi.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.flightapi.client.CrazySupplierOffer;
import com.example.flightapi.domain.Flight;

/**
 * FR-102 (response mapping), FR-103 (one record per offer), A-002 (CET → UTC),
 * A-007 (code normalisation), A-009 (fare = base + tax).
 */
class CrazySupplierMappingTest {

	private final FlightMapper mapper = new FlightMapper();

	private CrazySupplierOffer offer(String outbound, String inbound) {
		return new CrazySupplierOffer("BA", new BigDecimal("100"), new BigDecimal("20"),
				"mad", "LHR", outbound, inbound);
	}

	@Test
	@DisplayName("FR-103: inboundDateTime becomes the arrival of the same flight")
	void inboundDateTimeBecomesArrivalTime() {
		Flight flight = mapper.toFlight(offer("2027-06-01T09:00:00", "2027-06-01T11:00:00"));

		// exactly one record, outbound = departure, inbound = arrival (A-005)
		assertThat(flight.getDepartureTime()).isNotNull();
		assertThat(flight.getArrivalTime()).isNotNull();
		assertThat(flight.getArrivalTime()).isAfter(flight.getDepartureTime());
		assertThat(flight.getId()).isNull(); // FR-106
		assertThat(flight.getSupplier()).isEqualTo("CrazySupplier"); // FR-102
	}

	@Test
	@DisplayName("A-002: CET summer time (CEST, UTC+2) converts to UTC")
	void cetSummerTimeConvertsToUtc() {
		Flight flight = mapper.toFlight(offer("2027-06-01T09:00:00", "2027-06-01T11:00:00"));

		assertThat(flight.getDepartureTime()).isEqualTo(java.time.Instant.parse("2027-06-01T07:00:00Z"));
		assertThat(flight.getArrivalTime()).isEqualTo(java.time.Instant.parse("2027-06-01T09:00:00Z"));
	}

	@Test
	@DisplayName("A-002: CET winter time (UTC+1) converts to UTC")
	void cetWinterTimeConvertsToUtc() {
		Flight flight = mapper.toFlight(offer("2027-01-15T09:00:00", "2027-01-15T11:00:00"));

		assertThat(flight.getDepartureTime()).isEqualTo(java.time.Instant.parse("2027-01-15T08:00:00Z"));
		assertThat(flight.getArrivalTime()).isEqualTo(java.time.Instant.parse("2027-01-15T10:00:00Z"));
	}

	@Test
	@DisplayName("A-002: date-only values are read as midnight CET")
	void dateOnlyValuesAreMidnightCet() {
		Flight flight = mapper.toFlight(offer("2027-06-01", "2027-06-02"));

		assertThat(flight.getDepartureTime()).isEqualTo(java.time.Instant.parse("2027-05-31T22:00:00Z"));
		assertThat(flight.getArrivalTime()).isEqualTo(java.time.Instant.parse("2027-06-01T22:00:00Z"));
	}

	@Test
	@DisplayName("FR-102: fare = basePrice + tax, half-up to 2 decimals (A-009)")
	void fareIsBasePricePlusTaxRounded() {
		Flight rounded = mapper.toFlight(offer("2027-06-01T09:00:00", "2027-06-01T11:00:00"));
		assertThat(rounded.getFare()).isEqualByComparingTo("120.00");

		Flight odd = mapper.toFlight(new CrazySupplierOffer("IB", new BigDecimal("90.005"),
				new BigDecimal("0"), "MAD", "LHR", "2027-06-01T09:00:00", "2027-06-01T11:00:00"));
		assertThat(odd.getFare()).isEqualByComparingTo("90.01");
	}

	@Test
	@DisplayName("A-007: airport names are normalised to upper-case codes")
	void airportNamesAreNormalised() {
		Flight flight = mapper.toFlight(offer("2027-06-01T09:00:00", "2027-06-01T11:00:00"));

		assertThat(flight.getDepartureAirport()).isEqualTo("MAD");
		assertThat(flight.getDestinationAirport()).isEqualTo("LHR");
	}

	@Test
	@DisplayName("FR-102: a missing required field rejects the offer (client skips it)")
	void missingFieldIsRejected() {
		assertThatThrownBy(() -> mapper.toFlight(new CrazySupplierOffer(null, new BigDecimal("100"),
				new BigDecimal("20"), "MAD", "LHR", "2027-06-01T09:00:00", "2027-06-01T11:00:00")))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("carrier");

		assertThatThrownBy(() -> mapper.toFlight(offer("2027-06-01T09:00:00", null)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("inboundDateTime");
	}

	@Test
	@DisplayName("FR-102: an unparseable date-time rejects the offer")
	void unparseableDateTimeIsRejected() {
		assertThatThrownBy(() -> mapper.toFlight(offer("sometime soon", "2027-06-01T11:00:00")))
				.isInstanceOf(RuntimeException.class);
	}
}
