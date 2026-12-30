package com.example.flightapi.client;

import java.time.LocalDate;

/**
 * Request body of {@code POST https://api.crazy-supplier.com/flights}
 * (FR-101). Dates are local dates in the CET time zone (ISO_LOCAL_DATE).
 *
 * @param from departure airport code (upper case)
 * @param to destination airport code (upper case)
 * @param outboundDate departure date in CET
 * @param inboundDate arrival date in CET
 */
public record CrazySupplierRequest(
		String from,
		String to,
		LocalDate outboundDate,
		LocalDate inboundDate) {
}
