package com.example.flightapi.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A flight record (FR-001..FR-006).
 *
 * <p>Instances are either persisted own records (non-null {@code id}) or
 * ephemeral CrazySupplier offers merged into search results with a {@code null}
 * id (FR-106) — supplier offers are never written to the database.</p>
 */
@Entity
@Table(name = "flight")
public class Flight {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String airline;

	@Column(nullable = false, length = 100)
	private String supplier;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal fare;

	@Column(name = "departure_airport", nullable = false, length = 3)
	private String departureAirport;

	@Column(name = "destination_airport", nullable = false, length = 3)
	private String destinationAirport;

	@Column(name = "departure_time", nullable = false)
	private Instant departureTime;

	@Column(name = "arrival_time", nullable = false)
	private Instant arrivalTime;

	public Flight() {
	}

	public Flight(Long id, String airline, String supplier, BigDecimal fare, String departureAirport,
			String destinationAirport, Instant departureTime, Instant arrivalTime) {
		this.id = id;
		this.airline = airline;
		this.supplier = supplier;
		this.fare = fare;
		this.departureAirport = departureAirport;
		this.destinationAirport = destinationAirport;
		this.departureTime = departureTime;
		this.arrivalTime = arrivalTime;
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getAirline() {
		return airline;
	}

	public void setAirline(String airline) {
		this.airline = airline;
	}

	public String getSupplier() {
		return supplier;
	}

	public void setSupplier(String supplier) {
		this.supplier = supplier;
	}

	public BigDecimal getFare() {
		return fare;
	}

	public void setFare(BigDecimal fare) {
		this.fare = fare;
	}

	public String getDepartureAirport() {
		return departureAirport;
	}

	public void setDepartureAirport(String departureAirport) {
		this.departureAirport = departureAirport;
	}

	public String getDestinationAirport() {
		return destinationAirport;
	}

	public void setDestinationAirport(String destinationAirport) {
		this.destinationAirport = destinationAirport;
	}

	public Instant getDepartureTime() {
		return departureTime;
	}

	public void setDepartureTime(Instant departureTime) {
		this.departureTime = departureTime;
	}

	public Instant getArrivalTime() {
		return arrivalTime;
	}

	public void setArrivalTime(Instant arrivalTime) {
		this.arrivalTime = arrivalTime;
	}
}
