package com.example.flightapi.web.error;

/**
 * Thrown when a flight id does not exist (FR-002..FR-004) → 404 problem+json.
 */
public class FlightNotFoundException extends RuntimeException {

	private final long id;

	public FlightNotFoundException(long id) {
		super("Flight with id " + id + " does not exist");
		this.id = id;
	}

	public long getId() {
		return id;
	}
}
