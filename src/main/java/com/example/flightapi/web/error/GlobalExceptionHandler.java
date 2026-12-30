package com.example.flightapi.web.error;

import jakarta.servlet.http.HttpServletRequest;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * RFC 9457 {@code application/problem+json} error responses (FR-007, FR-008,
 * FR-009, NFR-004). Validation failures always carry an {@code errors} object
 * mapping field → message.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

	private static final String VALIDATION_TYPE = "/problems/validation-error";

	private static final String NOT_FOUND_TYPE = "/problems/not-found";

	private static final String MALFORMED_TYPE = "/problems/malformed-request";

	/** FR-007/FR-008: bean-validation failure in the request body. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ProblemDetail onBodyValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			errors.merge(error.getField(), String.valueOf(error.getDefaultMessage()), (a, b) -> a + "; " + b);
		}
		return validationProblem("Request body failed validation", errors, request);
	}

	/** FR-007: a single field failed a business/format/range check. */
	@ExceptionHandler(InvalidFieldException.class)
	public ProblemDetail onInvalidField(InvalidFieldException ex, HttpServletRequest request) {
		return validationProblem(ex.getMessage(), Map.of(ex.getField(), ex.getConstraintMessage()), request);
	}

	/** FR-007d/FR-007f: unparseable parameter values (e.g. a non-numeric id). */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ProblemDetail onTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
		String message = "invalid value '" + ex.getValue() + "'";
		return validationProblem("Invalid request parameter", Map.of(ex.getName(), message), request);
	}

	/** FR-009: malformed JSON body → 400 without an {@code errors} object. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ProblemDetail onUnreadable(HttpServletRequest request) {
		return problem(HttpStatus.BAD_REQUEST, MALFORMED_TYPE, "Malformed request",
				"Malformed JSON request body", request);
	}

	/** FR-002..FR-004: unknown flight id → 404. */
	@ExceptionHandler(FlightNotFoundException.class)
	public ProblemDetail onNotFound(FlightNotFoundException ex, HttpServletRequest request) {
		return problem(HttpStatus.NOT_FOUND, NOT_FOUND_TYPE, "Not found", ex.getMessage(), request);
	}

	private ProblemDetail validationProblem(String detail, Map<String, String> errors, HttpServletRequest request) {
		ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, VALIDATION_TYPE, "Validation failed", detail, request);
		problem.setProperty("errors", errors);
		return problem;
	}

	private ProblemDetail problem(HttpStatus status, String type, String title, String detail,
			HttpServletRequest request) {
		ProblemDetail problem = ProblemDetail.forStatus(status);
		problem.setType(URI.create(type));
		problem.setTitle(title);
		problem.setDetail(detail);
		problem.setInstance(URI.create(request.getRequestURI()));
		return problem;
	}
}
