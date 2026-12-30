package com.example.flightapi.web.error;

/**
 * A single invalid field (FR-007) → 400 problem+json with an {@code errors}
 * entry {@code field → message}.
 */
public class InvalidFieldException extends RuntimeException {

	private final String field;

	private final String message;

	public InvalidFieldException(String field, String message) {
		super(message);
		this.field = field;
		this.message = message;
	}

	public String getField() {
		return field;
	}

	public String getConstraintMessage() {
		return message;
	}
}
