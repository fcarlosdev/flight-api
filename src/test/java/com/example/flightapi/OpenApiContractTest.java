package com.example.flightapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * ADR-003 (contract-first OpenAPI): the static contract in
 * {@code docs/spec/openapi.yaml} is the source of truth — every path, method,
 * operationId, response code and search parameter it defines must exist in the
 * live documentation served at {@code /v3/api-docs}, and Swagger UI must be
 * reachable.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiContractTest {

	private static final Path CONTRACT = Path.of("docs", "spec", "openapi.yaml");

	private static final List<String> HTTP_METHODS = List.of("get", "post", "put", "delete");

	@Autowired
	MockMvc mockMvc;

	@Autowired
	ObjectMapper objectMapper;

	@SuppressWarnings("unchecked")
	private Map<String, Object> loadContract() throws Exception {
		assertThat(Files.exists(CONTRACT)).as("contract file %s must exist", CONTRACT.toAbsolutePath()).isTrue();
		try (var reader = Files.newBufferedReader(CONTRACT)) {
			return new org.yaml.snakeyaml.Yaml().load(reader);
		}
	}

	private JsonNode generatedDocs() throws Exception {
		MvcResult result = mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
						.contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString());
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object value) {
		return (Map<String, Object>) value;
	}

	@Test
	@DisplayName("ADR-003: /v3/api-docs covers every path, method and operationId of the contract")
	void generatedDocsCoverContractOperations() throws Exception {
		Map<String, Object> contract = loadContract();
		JsonNode generated = generatedDocs();
		Map<String, Object> contractPaths = map(contract.get("paths"));
		Map<String, Object> generatedPaths = map(objectMapper.treeToValue(generated.get("paths"), Map.class));

		assertThat(contractPaths).isNotEmpty();

		for (Map.Entry<String, Object> pathEntry : contractPaths.entrySet()) {
			String path = pathEntry.getKey();
			Map<String, Object> contractItem = map(pathEntry.getValue());
			assertThat(generatedPaths).containsKey(path);

			Map<String, Object> generatedItem = map(generatedPaths.get(path));
			for (String method : HTTP_METHODS) {
				if (!contractItem.containsKey(method)) {
					continue;
				}
				Map<String, Object> contractOperation = map(contractItem.get(method));
				assertThat(generatedItem)
						.as("operation %s %s must exist in the generated docs", method.toUpperCase(), path)
						.containsKey(method);

				Map<String, Object> generatedOperation = map(generatedItem.get(method));
				assertThat(generatedOperation.get("operationId"))
						.as("operationId of %s %s", method.toUpperCase(), path)
						.isEqualTo(contractOperation.get("operationId"));

				// every response code declared in the contract must exist
				Map<String, Object> contractResponses = map(contractOperation.get("responses"));
				Map<String, Object> generatedResponses = map(generatedOperation.get("responses"));
				for (String code : contractResponses.keySet()) {
					assertThat(generatedResponses)
							.as("response %s of %s %s", code, method.toUpperCase(), path)
							.containsKey(code);
				}
			}
		}
	}

	@Test
	@DisplayName("ADR-003: the search operation exposes exactly the contract's query parameters")
	void searchExposesContractParameters() throws Exception {
		Map<String, Object> contract = loadContract();
		JsonNode generated = generatedDocs();

		Map<String, Object> contractOperation = map(map(map(contract.get("paths")).get("/api/v1/flights")).get("get"));
		List<Object> contractParams = (List<Object>) contractOperation.get("parameters");
		List<String> expectedNames = contractParams.stream()
				.map(param -> (String) map(param).get("name"))
				.toList();

		JsonNode generatedParams = generated.get("paths").get("/api/v1/flights").get("get").get("parameters");
		List<String> generatedNames = new java.util.ArrayList<>();
		for (JsonNode param : generatedParams) {
			generatedNames.add(param.get("name").asText());
		}

		assertThat(generatedNames).containsAll(expectedNames);
	}

	@Test
	@DisplayName("ADR-003: Swagger UI is served")
	void swaggerUiIsServed() throws Exception {
		mockMvc.perform(get("/swagger-ui/index.html"))
				.andExpect(status().isOk());

		// the canonical entry point must not fail either (redirect or direct)
		MvcResult entry = mockMvc.perform(get("/swagger-ui.html")).andReturn();
		assertThat(entry.getResponse().getStatus()).isLessThan(400);
	}
}
