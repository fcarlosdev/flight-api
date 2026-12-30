package com.example.flightapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.flightapi.repository.FlightRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * FR-001 … FR-004 (CRUD round-trip), FR-008/FR-009 (error format).
 */
@SpringBootTest
@AutoConfigureMockMvc
class FlightCrudIntegrationTest {

	static final String VALID_BODY = """
			{
			  "airline": "Iberia",
			  "supplier": "Amadeus",
			  "fare": 243.50,
			  "departureAirport": "MAD",
			  "destinationAirport": "LHR",
			  "departureTime": "2027-06-01T07:30:00Z",
			  "arrivalTime": "2027-06-01T09:00:00Z"
			}""";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	ObjectMapper objectMapper;

	@Autowired
	FlightRepository repository;

	@BeforeEach
	void cleanDatabase() {
		repository.deleteAll();
	}

	@Test
	@DisplayName("FR-001: POST returns 201, Location header and the created flight")
	void createReturns201WithLocation() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/v1/flights")
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_BODY))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/api/v1/flights/")))
				.andExpect(jsonPath("$.airline").value("Iberia"))
				.andExpect(jsonPath("$.supplier").value("Amadeus"))
				.andExpect(jsonPath("$.fare").value(243.50))
				.andExpect(jsonPath("$.departureAirport").value("MAD"))
				.andExpect(jsonPath("$.destinationAirport").value("LHR"))
				.andExpect(jsonPath("$.departureTime").value("2027-06-01T07:30:00Z"))
				.andExpect(jsonPath("$.arrivalTime").value("2027-06-01T09:00:00Z"))
				.andReturn();

		JsonNode created = objectMapper.readTree(result.getResponse().getContentAsString());
		long id = created.get("id").asLong();

		// FR-002: the Location target returns the same flight
		mockMvc.perform(get("/api/v1/flights/" + id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.airline").value("Iberia"));

		// A-007: codes are stored normalised
		assertThat(repository.findById(id).orElseThrow().getDepartureAirport()).isEqualTo("MAD");
	}

	@Test
	@DisplayName("FR-002: GET by id returns the flight or a 404 problem")
	void getByIdReturnsFlightOr404() throws Exception {
		mockMvc.perform(get("/api/v1/flights/9999"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.type").value("/problems/not-found"))
				.andExpect(jsonPath("$.title").value("Not found"))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.detail").isNotEmpty());

		mockMvc.perform(post("/api/v1/flights")
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_BODY))
				.andExpect(status().isCreated());
	}

	@Test
	@DisplayName("FR-003: PUT fully replaces the flight or returns 404")
	void updateReplacesFlightOr404() throws Exception {
		MvcResult created = mockMvc.perform(post("/api/v1/flights")
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_BODY))
				.andExpect(status().isCreated())
				.andReturn();
		long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

		String updatedBody = """
				{
				  "airline": "Vueling",
				  "supplier": "Fareport",
				  "fare": 99.99,
				  "departureAirport": "bcn",
				  "destinationAirport": "cdg",
				  "departureTime": "2027-07-10T05:00:00Z",
				  "arrivalTime": "2027-07-10T07:00:00Z"
				}""";
		mockMvc.perform(put("/api/v1/flights/" + id)
						.contentType(MediaType.APPLICATION_JSON)
						.content(updatedBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.airline").value("Vueling"))
				.andExpect(jsonPath("$.fare").value(99.99))
				.andExpect(jsonPath("$.departureAirport").value("BCN"))
				.andExpect(jsonPath("$.destinationAirport").value("CDG"));

		// full replacement: old values are gone
		mockMvc.perform(get("/api/v1/flights/" + id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.supplier").value("Fareport"));

		mockMvc.perform(put("/api/v1/flights/424242")
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_BODY))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.type").value("/problems/not-found"));
	}

	@Test
	@DisplayName("FR-004: DELETE removes the flight; repeating stays 404")
	void deleteRemovesFlightOr404() throws Exception {
		MvcResult created = mockMvc.perform(post("/api/v1/flights")
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID_BODY))
				.andExpect(status().isCreated())
				.andReturn();
		long id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

		mockMvc.perform(delete("/api/v1/flights/" + id)).andExpect(status().isNoContent());
		mockMvc.perform(get("/api/v1/flights/" + id)).andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/v1/flights/" + id)).andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/v1/flights/424242"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.type").value("/problems/not-found"));
	}

	@Test
	@DisplayName("FR-009: unknown routes return a 404 problem+json")
	void unknownRouteReturnsProblemJson() throws Exception {
		mockMvc.perform(get("/api/v1/unknown"))
				.andExpect(status().isNotFound())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
						.contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").isNotEmpty());
	}
}
