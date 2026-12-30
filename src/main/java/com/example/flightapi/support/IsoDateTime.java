package com.example.flightapi.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Date/time and airport-code helpers.
 *
 * <ul>
 *   <li>Own data uses <b>UTC</b>: {@code ISO_DATE_TIME} values without an
 *       offset are read as UTC (A-006).</li>
 *   <li>CrazySupplier uses <b>CET</b> wall-clock values (date or date-time,
 *       A-002), converted to {@link Instant}s for storage/merging.</li>
 * </ul>
 */
public final class IsoDateTime {

	/** Time zone of the CrazySupplier API (CET/CEST, per the challenge). */
	public static final ZoneId CET = ZoneId.of("CET");

	private IsoDateTime() {
	}

	/**
	 * Parses an {@code ISO_DATE_TIME} value in UTC: an explicit offset ({@code Z}
	 * or {@code ±hh:mm}) is honoured, a missing offset is read as UTC (A-006).
	 *
	 * @throws DateTimeParseException if the value is not a valid ISO date-time
	 */
	public static Instant parseUtc(String value) {
		String text = value.trim();
		try {
			return Instant.parse(text);
		}
		catch (DateTimeParseException notAnInstant) {
			try {
				return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME).toInstant(ZoneOffset.UTC);
			}
			catch (DateTimeParseException ex) {
				throw new DateTimeParseException(
						"not a valid ISO_DATE_TIME (expected e.g. 2027-06-01T07:30:00Z)", text, 0, ex);
			}
		}
	}

	/**
	 * Parses a CrazySupplier CET value — either a local date or a local date-time
	 * (A-002) — into an {@link Instant}.
	 *
	 * @throws DateTimeParseException if the value is neither format
	 */
	public static Instant parseCet(String value) {
		String text = value.trim();
		try {
			return LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay(CET).toInstant();
		}
		catch (DateTimeParseException notADate) {
			return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME).atZone(CET).toInstant();
		}
	}

	/** Date part of an instant in the CET time zone (CrazySupplier request dates). */
	public static LocalDate cetDate(Instant instant) {
		return instant.atZone(CET).toLocalDate();
	}

	/** Today's date in CET, evaluated on the given clock (test-friendly). */
	public static LocalDate cetToday(Clock clock) {
		return LocalDate.now(clock.withZone(CET));
	}

	/** Normalises an airport code to upper case (A-007). */
	public static String normalizeCode(String code) {
		return code.trim().toUpperCase(Locale.ROOT);
	}

	/** Formats an instant as ISO-8601 UTC with a {@code Z} suffix. */
	public static String formatUtc(Instant instant) {
		return DateTimeFormatter.ISO_INSTANT.format(instant);
	}
}
