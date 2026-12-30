package com.example.flightapi;

import java.time.Clock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

/**
 * Application entry point. The {@link Clock} bean (UTC) pins "now" for the
 * CrazySupplier date derivation (A-003) and makes it test-friendly.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FlightApiV2Application {

	public static void main(String[] args) {
		SpringApplication.run(FlightApiV2Application.class, args);
	}

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

}
