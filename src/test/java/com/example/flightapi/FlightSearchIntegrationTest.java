package com.example.flightapi;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;

import com.example.flightapi.domain.Flight;
import com.example.flightapi.repository.FlightRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * FR-005 (all filters, AND semantics), FR-006 (ordering). CrazySupplier is
 * disabled in the test config, so this also exercises FR-107's "own data only"
 * behaviour (see {@code CrazySupplierSearchIntegrationTest} for the enabled
 * path).
 */
@SpringBootTest
@AutoConfigureMockMvc
class FlightSearchIntegrationTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	FlightRepository repository;

	@BeforeEach
	void seed() {
		repository.deleteAll();
		// IB2821 MAD→LHR
		repository.save(new Flight(null, "Iberia", "Amadeus", new BigDecimal("243.50"), "MAD", "LHR",
				Instant.parse("2027-06-01T07:30:00Z"), Instant.parse("2027-06-01T09:00:00Z")));
		// BA0123 MAD→LHR, later departure
		repository.save(new Flight(null, "British Airways", "Amadeus", new BigDecimal("198.00"), "MAD", "LHR",
				Instant.parse("2027-06-01T10:15:00Z"), Instant.parse("2027-06-01T12:45:00Z")));
		// IB0613 LHR→MAD
		repository.save(new Flight(null, "Iberia", "Amadeus", new BigDecimal("210.00"), "LHR", "MAD",
				Instant.parse("2027-06-02T06:00:00Z"), Instant.parse("2027-06-02T08:30:00Z")));
		// FR9001 MAD→DUB
		repository.save(new Flight(null, "Ryanair", "Fareport", new BigDecimal("59.99"), "MAD", "DUB",
				Instant.parse("2027-05-20T05:40:00Z"), Instant.parse("2027-05-20T07:20:00Z")));
	}

	@Test
	@DisplayName("FR-005: origin filter matches departureAirport case-insensitively")
	void originFilterIsCaseInsensitive() throws Exception {
		mockMvc.perform(get("/api/v1/flights").param("origin", "lhr"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].departureAirport").value("LHR"))
				.andExpect(jsonPath("$[0].airline").value("Iberia"));
	}

	@Test
	@DisplayName("FR-005: destination filter matches destinationAirport")
	void destinationFilter() throws Exception {
		mockMvc.perform(get("/api/v1/flights").param("destination", "DUB"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].airline").value("Ryanair"));
	}

	@Test
	@DisplayName("FR-005: airline filter is an exact, case-insensitive match")
	void airlineFilterIsExactAndCaseInsensitive() throws Exception {
		mockMvc.perform(get("/api/v1/flights").param("airline", "iberia"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));

		mockMvc.perform(get("/api/v1/flights").param("airline", "Ibe"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	@DisplayName("FR-005: departure range is inclusive on both bounds")
	void departureRangeIsInclusive() throws Exception {
		mockMvc.perform(get("/api/v1/flights")
						.param("departureFrom", "2027-06-01T07:30:00Z")
						.param("departureTo", "2027-06-01T10:15:00Z"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));

		// lower bound exclusive when moved past the first flight
		mockMvc.perform(get("/api/v1/flights")
						.param("departureFrom", "2027-06-01T07:31:00Z")
						.param("departureTo", "2027-06-01T10:15:00Z"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].airline").value("British Airways"));
	}

	@Test
	@DisplayName("FR-005: arrival range is inclusive on both bounds")
	void arrivalRangeIsInclusive() throws Exception {
		mockMvc.perform(get("/api/v1/flights")
						.param("arrivalFrom", "2027-06-02T08:30:00Z")
						.param("arrivalTo", "2027-06-02T08:30:00Z"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].airline").value("Iberia"));
	}

	@Test
	@DisplayName("FR-005: all filters combine with AND semantics")
	void combinedFiltersUseAndSemantics() throws Exception {
		mockMvc.perform(get("/api/v1/flights")
						.param("origin", "MAD")
						.param("destination", "LHR")
						.param("airline", "Iberia")
						.param("departureFrom", "2027-06-01T00:00:00Z")
						.param("departureTo", "2027-06-01T12:00:00Z"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].airline").value("Iberia"));

		// contradictory combination ⇒ empty
		mockMvc.perform(get("/api/v1/flights")
						.param("origin", "MAD")
						.param("destination", "LHR")
						.param("airline", "Ryanair"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	@DisplayName("FR-005: no filters returns all own flights")
	void noFiltersReturnsAllOwnFlights() throws Exception {
		mockMvc.perform(get("/api/v1/flights"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(4));
	}

	@Test
	@DisplayName("FR-006: sorted by departureTime ascending, then airline ascending")
	void resultsSortedByDepartureTimeThenAirline() throws Exception {
		mockMvc.perform(get("/api/v1/flights")
						.param("origin", "MAD")
						.param("destination", "LHR"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				// 07:30Z (Iberia) before 10:15Z (British Airways)
				.andExpect(jsonPath("$[0].airline").value("Iberia"))
				.andExpect(jsonPath("$[1].airline").value("British Airways"));

		// equal departureTime ⇒ airline decides
		repository.deleteAll();
		repository.save(new Flight(null, "Wizz Air", "Amadeus", new BigDecimal("70.00"), "MAD", "LHR",
				Instant.parse("2027-06-01T07:30:00Z"), Instant.parse("2027-06-01T09:00:00Z")));
		repository.save(new Flight(null, "Air Europa", "Amadeus", new BigDecimal("75.00"), "MAD", "LHR",
				Instant.parse("2027-06-01T07:30:00Z"), Instant.parse("2027-06-01T09:00:00Z")));

		mockMvc.perform(get("/api/v1/flights").param("origin", "MAD").param("destination", "LHR"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].airline").value("Air Europa"))
				.andExpect(jsonPath("$[1].airline").value("Wizz Air"));
	}
}
