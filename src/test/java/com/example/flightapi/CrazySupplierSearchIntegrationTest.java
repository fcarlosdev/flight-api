package com.example.flightapi;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;

import com.example.flightapi.domain.Flight;
import com.example.flightapi.repository.FlightRepository;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.github.tomakehurst.wiremock.WireMockServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * FR-100 (merge), FR-102/FR-103 (mapping through the full HTTP stack),
 * FR-105 (supplier down ⇒ own data), FR-106 (no ids for supplier results),
 * FR-107 (toggle on) and FR-109 (no de-duplication) — the real client
 * against a WireMock CrazySupplier, still fully offline (NFR-005).
 */
@SpringBootTest
@AutoConfigureMockMvc
class CrazySupplierSearchIntegrationTest {

	static WireMockServer wireMock;

	@DynamicPropertySource
	static void crazySupplier(DynamicPropertyRegistry registry) {
		registry.add("crazy-supplier.enabled", () -> "true");
		registry.add("crazy-supplier.base-url", () -> wireMock.baseUrl());
	}

	@BeforeAll
	static void startWireMock() {
		wireMock = new WireMockServer(wireMockConfig().dynamicPort());
		wireMock.start();
	}

	@AfterAll
	static void stopWireMock() {
		wireMock.stop();
	}

	@Autowired
	MockMvc mockMvc;

	@Autowired
	FlightRepository repository;

	@Autowired
	ObjectMapper objectMapper;

	@BeforeEach
	void seedAndReset() {
		repository.deleteAll();
		wireMock.resetAll();
		// own IB2821 MAD→LHR, departs 07:30Z
		repository.save(new Flight(null, "Iberia", "Amadeus", new BigDecimal("243.50"), "MAD", "LHR",
				Instant.parse("2027-06-01T07:30:00Z"), Instant.parse("2027-06-01T09:00:00Z")));
	}

	private void stubOffers(String body) {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody(body)));
	}

	private JsonNode search(String... params) throws Exception {
		var request = get("/api/v1/flights");
		for (int i = 0; i < params.length; i += 2) {
			request = request.param(params[i], params[i + 1]);
		}
		MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString());
	}

	private static final String BA_OFFER = """
			{
			  "carrier": "BA",
			  "basePrice": 100,
			  "tax": 20,
			  "departureAirportName": "MAD",
			  "arrivalAirportName": "LHR",
			  "outboundDateTime": "2027-06-01T09:00:00",
			  "inboundDateTime": "2027-06-01T11:00:00"
			}""";

	@Test
	@DisplayName("FR-100: own flights and CrazySupplier offers are merged in one response")
	void combinedSearchMergesBothSources() throws Exception {
		stubOffers("[" + BA_OFFER + "]");

		JsonNode results = search("origin", "MAD", "destination", "LHR");

		assertThat(results.isArray()).isTrue();
		assertThat(results.size()).isEqualTo(2);
		// supplier departs 07:00Z ⇒ first; own 07:30Z ⇒ second (FR-006)
		assertThat(results.get(0).get("supplier").asText()).isEqualTo("CrazySupplier");
		assertThat(results.get(0).get("airline").asText()).isEqualTo("BA");
		assertThat(results.get(0).get("fare").decimalValue()).isEqualByComparingTo("120.00");
		assertThat(results.get(0).get("departureAirport").asText()).isEqualTo("MAD");
		assertThat(results.get(1).get("supplier").asText()).isEqualTo("Amadeus");
		assertThat(results.get(1).get("airline").asText()).isEqualTo("Iberia");
	}

	@Test
	@DisplayName("FR-105: supplier returning 500 ⇒ own flights only, request still 200")
	void supplierDownStillReturnsOwnFlights() throws Exception {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(500)));

		JsonNode results = search("origin", "MAD", "destination", "LHR");

		assertThat(results.size()).isEqualTo(1);
		assertThat(results.get(0).get("airline").asText()).isEqualTo("Iberia");
	}

	@Test
	@DisplayName("FR-106: supplier results carry no id, own results do")
	void supplierOffersHaveNullId() throws Exception {
		stubOffers("[" + BA_OFFER + "]");

		JsonNode results = search("origin", "MAD", "destination", "LHR");

		assertThat(results.get(0).has("id")).isTrue();
		assertThat(results.get(0).get("id").isNull()).isTrue();
		assertThat(results.get(1).get("id").isIntegralNumber()).isTrue();
	}

	@Test
	@DisplayName("FR-109: an equivalent supplier offer is kept alongside the own flight")
	void duplicatesAreKept() throws Exception {
		// same route, same carrier spelling, same times as the own flight
		repository.deleteAll();
		repository.save(new Flight(null, "BA", "Amadeus", new BigDecimal("120.00"), "MAD", "LHR",
				Instant.parse("2027-06-01T07:00:00Z"), Instant.parse("2027-06-01T09:00:00Z")));
		stubOffers("""
				{
				  "carrier": "BA",
				  "basePrice": 100,
				  "tax": 20,
				  "departureAirportName": "MAD",
				  "arrivalAirportName": "LHR",
				  "outboundDateTime": "2027-06-01T09:00:00",
				  "inboundDateTime": "2027-06-01T11:00:00"
				}""");

		JsonNode results = search("origin", "MAD", "destination", "LHR");

		assertThat(results.size()).isEqualTo(2);
		long withId = 0;
		long withoutId = 0;
		for (JsonNode node : results) {
			if (node.get("id").isNull()) {
				withoutId++;
			}
			else {
				withId++;
			}
		}
		assertThat(withId).isEqualTo(1);
		assertThat(withoutId).isEqualTo(1);
	}

	@Test
	@DisplayName("FR-104: the airline filter applies to CrazySupplier results as well")
	void airlineFilterAppliesToSupplierResults() throws Exception {
		stubOffers("""
				[
				  {
				    "carrier": "BA",
				    "basePrice": 100,
				    "tax": 20,
				    "departureAirportName": "MAD",
				    "arrivalAirportName": "LHR",
				    "outboundDateTime": "2027-06-01T09:00:00",
				    "inboundDateTime": "2027-06-01T11:00:00"
				  },
				  {
				    "carrier": "IB",
				    "basePrice": 90,
				    "tax": 10,
				    "departureAirportName": "MAD",
				    "arrivalAirportName": "LHR",
				    "outboundDateTime": "2027-06-01T10:00:00",
				    "inboundDateTime": "2027-06-01T12:00:00"
				  }
				]""");

		// own flight is Iberia — filtered out; only the BA offer survives
		JsonNode results = search("origin", "MAD", "destination", "LHR", "airline", "BA");

		assertThat(results.size()).isEqualTo(1);
		assertThat(results.get(0).get("airline").asText()).isEqualTo("BA");
		assertThat(results.get(0).get("supplier").asText()).isEqualTo("CrazySupplier");
	}

	@Test
	@DisplayName("FR-107: without origin+destination the supplier is not called")
	void supplierIsNotCalledWithoutRoute() throws Exception {
		JsonNode results = search("airline", "Iberia");

		assertThat(results.size()).isEqualTo(1);
		assertThat(wireMock.findAll(com.github.tomakehurst.wiremock.client.WireMock
				.postRequestedFor(urlEqualTo("/flights")))).isEmpty();
	}
}
