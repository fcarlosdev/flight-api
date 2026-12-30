package com.example.flightapi.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;

import tools.jackson.databind.ObjectMapper;

/**
 * FR-101 (request shape), FR-102 (response parsing), FR-105 (fail-open) and
 * FR-108 (timeouts) against a real WireMock stub — no Spring context, no
 * external network (NFR-005).
 */
class CrazySupplierClientTest {

	WireMockServer wireMock;

	ObjectMapper objectMapper = new ObjectMapper();

	CrazySupplierClient client;

	CrazySupplierClient shortTimeoutClient;

	@BeforeEach
	void setUp() {
		WireMockConfiguration config = wireMockConfig().dynamicPort();
		wireMock = new WireMockServer(config);
		wireMock.start();
		client = buildClient(Duration.ofSeconds(3));
		shortTimeoutClient = buildClient(Duration.ofMillis(200));
	}

	@AfterEach
	void tearDown() {
		wireMock.stop();
	}

	private CrazySupplierClient buildClient(Duration readTimeout) {
		// HTTP/1.1: the JDK client's HTTP/2 streams get reset by WireMock's Jetty
		HttpClient httpClient = HttpClient.newBuilder()
				.version(HttpClient.Version.HTTP_1_1)
				.build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
		factory.setReadTimeout(readTimeout);
		RestClient restClient = RestClient.builder()
				.baseUrl(wireMock.baseUrl())
				.requestFactory(factory)
				.build();
		return new CrazySupplierClient(restClient, objectMapper);
	}

	private CrazySupplierRequest sampleRequest() {
		return new CrazySupplierRequest("MAD", "LHR", LocalDate.parse("2027-06-01"), LocalDate.parse("2027-06-01"));
	}

	@Test
	@DisplayName("FR-101: sends POST /flights with from/to/outboundDate/inboundDate")
	void sendsExpectedRequest() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody("[]")));

		client.search(sampleRequest());

		wireMock.verify(postRequestedFor(urlEqualTo("/flights"))
				.withRequestBody(equalToJson("""
						{
						  "from": "MAD",
						  "to": "LHR",
						  "outboundDate": "2027-06-01",
						  "inboundDate": "2027-06-01"
						}""")));
	}

	@Test
	@DisplayName("FR-102/FR-103: an offer array maps to one flight record per offer")
	void mapsOffers() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody("""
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
						    "basePrice": 90.5,
						    "tax": 9.5,
						    "departureAirportName": "MAD",
						    "arrivalAirportName": "LHR",
						    "outboundDateTime": "2027-06-01",
						    "inboundDateTime": "2027-06-01"
						  }
						]""")));

		List<CrazySupplierOffer> offers = client.search(sampleRequest());

		assertThat(offers).hasSize(2);
		assertThat(offers.get(0).carrier()).isEqualTo("BA");
		assertThat(offers.get(0).basePrice()).isEqualByComparingTo("100");
		assertThat(offers.get(1).carrier()).isEqualTo("IB");
		assertThat(offers.get(1).tax()).isEqualByComparingTo("9.5");
	}

	@Test
	@DisplayName("A-001: a single offer object (not an array) is accepted")
	void acceptsSingleObjectResponse() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody("""
						{
						  "carrier": "IB",
						  "basePrice": 90,
						  "tax": 10,
						  "departureAirportName": "MAD",
						  "arrivalAirportName": "LHR",
						  "outboundDateTime": "2027-06-01T09:00:00",
						  "inboundDateTime": "2027-06-01T11:00:00"
						}""")));

		List<CrazySupplierOffer> offers = client.search(sampleRequest());

		assertThat(offers).hasSize(1);
		assertThat(offers.get(0).carrier()).isEqualTo("IB");
	}

	@Test
	@DisplayName("FR-105: HTTP 500 → empty list, no exception")
	void onHttpErrorReturnsEmpty() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(500)));

		assertThat(client.search(sampleRequest())).isEmpty();
	}

	@Test
	@DisplayName("FR-105: HTTP 404 → empty list, no exception")
	void onNotFoundErrorReturnsEmpty() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(404)));

		assertThat(client.search(sampleRequest())).isEmpty();
	}

	@Test
	@DisplayName("FR-108/FR-105: read timeout → empty list within the timeout budget")
	void onTimeoutReturnsEmpty() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse()
				.withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody("[]")
				.withFixedDelay(2_000)));

		long start = System.nanoTime();
		List<CrazySupplierOffer> result = shortTimeoutClient.search(sampleRequest());
		long elapsedMs = (System.nanoTime() - start) / 1_000_000;

		assertThat(result).isEmpty();
		assertThat(elapsedMs).isLessThan(1_500);
	}

	@Test
	@DisplayName("FR-105: malformed JSON body → empty list")
	void malformedReturnsEmpty() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody("<html>oops</html>")));

		assertThat(client.search(sampleRequest())).isEmpty();
	}

	@Test
	@DisplayName("FR-105: unexpected payload shape (e.g. scalar) → empty list")
	void unexpectedPayloadReturnsEmpty() {
		wireMock.stubFor(post(urlEqualTo("/flights")).willReturn(aResponse().withStatus(200)
				.withHeader("Content-Type", "application/json")
				.withBody("\"just a string\"")));

		assertThat(client.search(sampleRequest())).isEmpty();
	}
}
