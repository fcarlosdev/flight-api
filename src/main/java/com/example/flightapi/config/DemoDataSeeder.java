package com.example.flightapi.config;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.example.flightapi.domain.Flight;
import com.example.flightapi.repository.FlightRepository;

/**
 * Optional demo data for local exploration (A-018): enabled with
 * {@code app.seed.enabled=true} (or {@code APP_SEED_ENABLED=true}).
 * Never active in tests.
 */
@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

	private final FlightRepository repository;

	public DemoDataSeeder(FlightRepository repository) {
		this.repository = repository;
	}

	@Override
	public void run(String... args) {
		if (repository.count() > 0) {
			return;
		}
		repository.save(new Flight(null, "Iberia", "Amadeus", new BigDecimal("243.50"), "MAD", "LHR",
				Instant.parse("2027-06-01T07:30:00Z"), Instant.parse("2027-06-01T09:00:00Z")));
		repository.save(new Flight(null, "British Airways", "Amadeus", new BigDecimal("198.00"), "LHR", "MAD",
				Instant.parse("2027-06-01T10:15:00Z"), Instant.parse("2027-06-01T12:45:00Z")));
		repository.save(new Flight(null, "Ryanair", "Fareport", new BigDecimal("59.99"), "MAD", "DUB",
				Instant.parse("2027-06-02T05:40:00Z"), Instant.parse("2027-06-02T07:20:00Z")));
	}
}
