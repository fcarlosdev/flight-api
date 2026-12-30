package com.example.flightapi;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.flightapi.repository.FlightRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * FR-007a … FR-007f — one test method per letter — plus FR-008/NFR-004
 * (error responses are RFC 9457 {@code application/problem+json} with an
 * {@code errors} map).
 */
@SpringBootTest
@AutoConfigureMockMvc
class FlightValidationTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	FlightRepository repository;

	@BeforeEach
	void cleanDatabase() {
		repository.deleteAll();
	}

	private void postExpecting400(String body, String errorField) throws Exception {
		mockMvc.perform(post("/api/v1/flights")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.errors." + errorField).isNotEmpty());
	}

	@Test
	@DisplayName("FR-007a: missing, blank or over-long required fields → 400 + errors")
	void missingOrBlankFieldIsRejected() throws Exception {
		postExpecting400("""
				{
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""", "airline");

		postExpecting400("""
				{
				  "airline": "   ",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""", "airline");

		postExpecting400("""
				{
				  "airline": "%s",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""".formatted("x".repeat(101)), "airline");
	}

	@Test
	@DisplayName("FR-007b: airport code that is not exactly 3 letters → 400 + errors")
	void airportCodeMustBeThreeLetters() throws Exception {
		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD1",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""", "departureAirport");

		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "MA",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""", "destinationAirport");
	}

	@Test
	@DisplayName("FR-007c: fare < 0 or more than 2 decimals → 400 + errors")
	void fareRangeAndScaleAreChecked() throws Exception {
		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": -5,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""", "fare");

		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": 10.999,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""", "fare");
	}

	@Test
	@DisplayName("FR-007d: unparseable date-time → 400 + errors")
	void dateTimesMustBeIsoDateTime() throws Exception {
		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "next monday",
				  "arrivalTime": "2027-06-01T09:00:00Z"
				}""", "departureTime");

		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "01/06/2027"
				}""", "arrivalTime");
	}

	@Test
	@DisplayName("FR-007e: arrivalTime not strictly after departureTime → 400 + errors")
	void arrivalMustBeAfterDeparture() throws Exception {
		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T09:00:00Z",
				  "arrivalTime": "2027-06-01T07:30:00Z"
				}""", "arrivalTime");

		postExpecting400("""
				{
				  "airline": "Iberia",
				  "supplier": "Amadeus",
				  "fare": 10.00,
				  "departureAirport": "MAD",
				  "destinationAirport": "LHR",
				  "departureTime": "2027-06-01T07:30:00Z",
				  "arrivalTime": "2027-06-01T07:30:00Z"
				}""", "arrivalTime");
	}

	@Test
	@DisplayName("FR-007f: invalid search range or unparseable search parameter → 400 + errors")
	void searchParametersAreValidated() throws Exception {
		// inverted range
		mockMvc.perform(get("/api/v1/flights")
						.param("departureFrom", "2027-06-10T00:00:00Z")
						.param("departureTo", "2027-06-01T00:00:00Z"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.departureFrom").isNotEmpty());

		mockMvc.perform(get("/api/v1/flights")
						.param("arrivalFrom", "2027-06-10T00:00:00Z")
						.param("arrivalTo", "2027-06-01T00:00:00Z"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.arrivalFrom").isNotEmpty());

		// unparseable date-time
		mockMvc.perform(get("/api/v1/flights").param("departureFrom", "yesterday"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.departureFrom").isNotEmpty());

		// bad airport code
		mockMvc.perform(get("/api/v1/flights").param("origin", "MA"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.origin").isNotEmpty());

		// non-numeric path id
		mockMvc.perform(get("/api/v1/flights/abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.id").isNotEmpty());
	}

	@Test
	@DisplayName("FR-008/NFR-004: error responses are RFC 9457 problem+json")
	void errorResponsesUseProblemJson() throws Exception {
		mockMvc.perform(post("/api/v1/flights")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{ not json"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.type").isNotEmpty())
				.andExpect(jsonPath("$.title").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").isNotEmpty());

		mockMvc.perform(post("/api/v1/flights")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "airline": "Iberia",
								  "supplier": "Amadeus",
								  "fare": -1,
								  "departureAirport": "MAD1",
								  "destinationAirport": "LHR",
								  "departureTime": "2027-06-01T07:30:00Z",
								  "arrivalTime": "2027-06-01T09:00:00Z"
								}"""))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.type").value("/problems/validation-error"))
				.andExpect(jsonPath("$.title").value("Validation failed"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").isNotEmpty())
				.andExpect(jsonPath("$.errors.fare").isNotEmpty())
				.andExpect(jsonPath("$.errors.departureAirport").isNotEmpty());
	}
}
