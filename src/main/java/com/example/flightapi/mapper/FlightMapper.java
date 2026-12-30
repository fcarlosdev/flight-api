package com.example.flightapi.mapper;

import com.example.flightapi.client.CrazySupplierOffer;
import com.example.flightapi.domain.Flight;
import com.example.flightapi.support.IsoDateTime;
import com.example.flightapi.web.dto.FlightRequest;
import com.example.flightapi.web.dto.FlightResponse;

import java.math.RoundingMode;
import java.time.Instant;

import org.springframework.stereotype.Component;

/**
 * Mapping between wire DTOs, the {@link Flight} domain object and CrazySupplier
 * offers (FR-102). Stateless and side-effect free.
 */
@Component
public class FlightMapper {

	public FlightResponse toResponse(Flight flight) {
		return new FlightResponse(
				flight.getId(),
				flight.getAirline(),
				flight.getSupplier(),
				flight.getFare(),
				flight.getDepartureAirport(),
				flight.getDestinationAirport(),
				flight.getDepartureTime(),
				flight.getArrivalTime());
	}

	/** Full replacement of an existing entity from a validated request (FR-003). */
	public void updateEntity(Flight flight, FlightRequest request, Instant departureTime, Instant arrivalTime) {
		flight.setAirline(request.airline().trim());
		flight.setSupplier(request.supplier().trim());
		flight.setFare(request.fare());
		flight.setDepartureAirport(IsoDateTime.normalizeCode(request.departureAirport()));
		flight.setDestinationAirport(IsoDateTime.normalizeCode(request.destinationAirport()));
		flight.setDepartureTime(departureTime);
		flight.setArrivalTime(arrivalTime);
	}

	/**
	 * Maps a CrazySupplier offer to a flight (FR-102, FR-103):
	 * {@code carrier → airline}, {@code basePrice + tax → fare} (A-009),
	 * airport names normalised to codes (A-007), CET date(-time)s → UTC
	 * instants (A-002), {@code id} stays {@code null} (FR-106).
	 *
	 * @throws IllegalArgumentException if a required offer field is missing
	 *                                 (the offer is then skipped by the client)
	 */
	public Flight toFlight(CrazySupplierOffer offer) {
		if (offer == null) {
			throw new IllegalArgumentException("offer must not be null");
		}
		require(offer.carrier(), "carrier");
		require(offer.basePrice(), "basePrice");
		require(offer.tax(), "tax");
		require(offer.departureAirportName(), "departureAirportName");
		require(offer.arrivalAirportName(), "arrivalAirportName");
		require(offer.outboundDateTime(), "outboundDateTime");
		require(offer.inboundDateTime(), "inboundDateTime");

		Flight flight = new Flight();
		flight.setAirline(offer.carrier().trim());
		flight.setSupplier("CrazySupplier");
		flight.setFare(offer.basePrice().add(offer.tax()).setScale(2, RoundingMode.HALF_UP));
		flight.setDepartureAirport(IsoDateTime.normalizeCode(offer.departureAirportName()));
		flight.setDestinationAirport(IsoDateTime.normalizeCode(offer.arrivalAirportName()));
		flight.setDepartureTime(IsoDateTime.parseCet(offer.outboundDateTime()));
		flight.setArrivalTime(IsoDateTime.parseCet(offer.inboundDateTime()));
		return flight;
	}

	private void require(Object value, String field) {
		if (value == null) {
			throw new IllegalArgumentException("offer field '" + field + "' is missing");
		}
	}
}
