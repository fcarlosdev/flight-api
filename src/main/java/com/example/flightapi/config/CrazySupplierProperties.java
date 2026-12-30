package com.example.flightapi.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuration for the external CrazySupplier API (FR-101, FR-107, FR-108,
 * NFR-003). Overridable via environment variables, e.g.
 * {@code CRAZY_SUPPLIER_BASE_URL}, {@code CRAZY_SUPPLIER_ENABLED}.
 */
@ConfigurationProperties(prefix = "crazy-supplier")
public record CrazySupplierProperties(
		boolean enabled,
		String baseUrl,
		Duration connectTimeout,
		Duration readTimeout) {
}
