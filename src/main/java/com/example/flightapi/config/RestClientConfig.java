package com.example.flightapi.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Wiring for the CrazySupplier {@link RestClient} with explicit connect and
 * read timeouts (FR-108, ADR-002). The base URL comes from configuration so
 * tests can point it at a WireMock stub.
 */
@Configuration
public class RestClientConfig {

	@Bean
	RestClient crazySupplierRestClient(CrazySupplierProperties properties) {
		HttpClient httpClient = HttpClient.newBuilder()
				// Explicit HTTP/1.1: predictable request/response framing for a
				// simple POST API, and no HTTP/2 stream resets against test stubs.
				.version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(properties.connectTimeout())
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(properties.readTimeout());

		return RestClient.builder()
				.baseUrl(properties.baseUrl())
				.requestFactory(requestFactory)
				.build();
	}
}
