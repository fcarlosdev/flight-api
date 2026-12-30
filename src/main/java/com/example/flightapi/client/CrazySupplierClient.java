package com.example.flightapi.client;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Thin client for CrazySupplier (FR-101): {@code POST {base-url}/flights}.
 *
 * <p><b>Fail-open (FR-105, ADR-002):</b> connect/read timeouts, HTTP 4xx/5xx
 * and malformed or unexpected responses never propagate — the client logs a
 * {@code WARN} without a stack trace (NFR-006) and returns an empty list, so
 * search always falls back to the own data.</p>
 *
 * <p>The response body is tolerated as either a JSON array of offers or a
 * single offer object (A-001).</p>
 */
@Component
public class CrazySupplierClient {

	private static final Logger log = LoggerFactory.getLogger(CrazySupplierClient.class);

	private static final String SUPPLIER_PATH = "/flights";

	private final RestClient restClient;

	private final ObjectMapper objectMapper;

	public CrazySupplierClient(RestClient crazySupplierRestClient, ObjectMapper objectMapper) {
		this.restClient = crazySupplierRestClient;
		this.objectMapper = objectMapper;
	}

	/**
	 * Fetches offers for the given route. Never throws (FR-105).
	 *
	 * @return the mapped offers, or an empty list on any failure
	 */
	public List<CrazySupplierOffer> search(CrazySupplierRequest request) {
		try {
			String body = restClient.post()
					.uri(SUPPLIER_PATH)
					.contentType(MediaType.APPLICATION_JSON)
					.body(request)
					.retrieve()
					.body(String.class);
			return parseOffers(body);
		}
		catch (Exception ex) {
			// Fail-open: expected external failure — WARN without stack trace (NFR-006).
			log.warn("CrazySupplier request failed ({}); returning own data only", rootMessage(ex));
			return List.of();
		}
	}

	private List<CrazySupplierOffer> parseOffers(String body) {
		if (body == null || body.isBlank()) {
			log.warn("CrazySupplier returned an empty body; returning own data only");
			return List.of();
		}
		JsonNode root;
		try {
			root = objectMapper.readTree(body);
		}
		catch (Exception ex) {
			log.warn("CrazySupplier returned a malformed body ({}); returning own data only", rootMessage(ex));
			return List.of();
		}
		try {
			if (!root.isArray()) {
				// Single offer object (A-001)
				return List.of(toOffer(root));
			}
			java.util.ArrayList<CrazySupplierOffer> result = new java.util.ArrayList<>(root.size());
			for (JsonNode node : root) {
				result.add(toOffer(node));
			}
			return result;
		}
		catch (Exception ex) {
			log.warn("CrazySupplier returned an unexpected payload ({}); returning own data only", rootMessage(ex));
			return List.of();
		}
	}

	private CrazySupplierOffer toOffer(JsonNode node) {
		return objectMapper.treeToValue(node, CrazySupplierOffer.class);
	}

	private static String rootMessage(Throwable ex) {
		Throwable cause = ex;
		while (cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		String message = cause.getMessage();
		return (message != null) ? cause.getClass().getSimpleName() + ": " + message : cause.getClass().getSimpleName();
	}
}
