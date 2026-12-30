package com.example.flightapi.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/**
 * One offer as returned by CrazySupplier (FR-101, A-001, A-002).
 *
 * <p>All fields are kept as raw strings/decimals: parsing of the CET
 * date(-time) values and the fare arithmetic happen in the mapper (FR-102), so
 * this record only mirrors the wire format.</p>
 *
 * @param carrier airline name
 * @param basePrice price without tax
 * @param tax tax to add to the base price
 * @param departureAirportName 3-letter departure airport code
 * @param arrivalAirportName 3-letter arrival airport code
 * @param outboundDateTime CET local date or date-time of the departure
 * @param inboundDateTime CET local date or date-time of the arrival
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CrazySupplierOffer(
		String carrier,
		BigDecimal basePrice,
		BigDecimal tax,
		String departureAirportName,
		String arrivalAirportName,
		String outboundDateTime,
		String inboundDateTime) {
}
