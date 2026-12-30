package com.example.flightapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.flightapi.client.CrazySupplierClient;
import com.example.flightapi.client.CrazySupplierOffer;
import com.example.flightapi.client.CrazySupplierRequest;
import com.example.flightapi.config.CrazySupplierProperties;
import com.example.flightapi.domain.Flight;
import com.example.flightapi.mapper.FlightMapper;
import com.example.flightapi.web.dto.FlightSearchParams;
import com.example.flightapi.web.error.InvalidFieldException;

/**
 * FR-100 (merge), FR-101 (date derivation), FR-104 (in-process filtering),
 * FR-105 (never fails on supplier problems), FR-107 (toggle) and FR-006
 * (ordering) — with the external client mocked and a fixed {@link Clock}.
 */
@ExtendWith(MockitoExtension.class)
class FlightSearchServiceTest {

	@Mock
	FlightService flightService;

	@Mock
	CrazySupplierClient crazySupplierClient;

	final FlightMapper mapper = new FlightMapper();

	final Clock fixedClock = Clock.fixed(Instant.parse("2027-03-05T12:00:00Z"), ZoneId.of("CET"));

	FlightSearchService enabledService;

	FlightSearchService disabledService;

	@BeforeEach
	void setUp() {
		enabledService = new FlightSearchService(flightService, crazySupplierClient,
				new CrazySupplierProperties(true, "http://localhost:1", Duration.ofSeconds(1),
						Duration.ofSeconds(1)),
				mapper, fixedClock);
		disabledService = new FlightSearchService(flightService, crazySupplierClient,
				new CrazySupplierProperties(false, "http://localhost:1", Duration.ofSeconds(1),
						Duration.ofSeconds(1)),
				mapper, fixedClock);
	}

	private static Flight ownFlight(String airline, String depAirport, String destAirport, String departure,
			String arrival) {
		return new Flight(1L, airline, "Amadeus", new BigDecimal("100.00"), depAirport, destAirport,
				Instant.parse(departure), Instant.parse(arrival));
	}

	private static CrazySupplierOffer offer(String carrier, String outbound, String inbound) {
		return new CrazySupplierOffer(carrier, new BigDecimal("90"), new BigDecimal("10"),
				"MAD", "LHR", outbound, inbound);
	}

	private static FlightSearchParams params(String origin, String destination, String airline,
			String departureFrom, String departureTo, String arrivalFrom, String arrivalTo) {
		return new FlightSearchParams(origin, destination, airline, departureFrom, departureTo,
				arrivalFrom, arrivalTo);
	}

	@Test
	@DisplayName("FR-100: own flights and supplier offers are merged into one list")
	void mergesOwnAndSupplierResults() {
		Flight own = ownFlight("Iberia", "MAD", "LHR", "2027-06-01T07:30:00Z", "2027-06-01T09:00:00Z");
		when(flightService.searchOwn(any())).thenReturn(List.of(own));
		when(crazySupplierClient.search(any()))
				.thenReturn(List.of(offer("BA", "2027-06-01T09:00:00", "2027-06-01T11:00:00")));

		List<Flight> results = enabledService.search(params("MAD", "LHR", null, null, null, null, null));

		assertThat(results).hasSize(2);
		// supplier departs 07:00Z (CET 09:00) before own 07:30Z ⇒ sorted first
		assertThat(results.get(0).getAirline()).isEqualTo("BA");
		assertThat(results.get(0).getSupplier()).isEqualTo("CrazySupplier");
		assertThat(results.get(0).getId()).isNull(); // FR-106
		assertThat(results.get(1).getAirline()).isEqualTo("Iberia");
	}

	@Test
	@DisplayName("FR-107: with the toggle off, CrazySupplier is never called")
	void disabledSupplierIsNotCalled() {
		when(flightService.searchOwn(any()))
				.thenReturn(List.of(ownFlight("Iberia", "MAD", "LHR", "2027-06-01T07:30:00Z",
						"2027-06-01T09:00:00Z")));

		List<Flight> results = disabledService.search(params("MAD", "LHR", null, null, null, null, null));

		assertThat(results).hasSize(1);
		verify(crazySupplierClient, never()).search(any());
	}

	@Test
	@DisplayName("FR-101: origin and destination are required to call the supplier")
	void supplierIsOnlyCalledWithOriginAndDestination() {
		when(flightService.searchOwn(any())).thenReturn(List.of());

		enabledService.search(params("MAD", null, null, null, null, null, null));
		verify(crazySupplierClient, never()).search(any());

		enabledService.search(params(null, "LHR", null, null, null, null, null));
		verify(crazySupplierClient, never()).search(any());

		enabledService.search(params("MAD", "LHR", null, null, null, null, null));
		verify(crazySupplierClient).search(any());
	}

	@Test
	@DisplayName("FR-101: outboundDate/inboundDate derive from the query dates (A-003/A-004)")
	void supplierRequestDatesComeFromQueryParams() {
		when(flightService.searchOwn(any())).thenReturn(List.of());
		when(crazySupplierClient.search(any())).thenReturn(List.of());

		enabledService.search(params("mad", "lhr", null,
				"2027-06-01T07:30:00Z", null, "2027-06-02T08:30:00Z", null));

		ArgumentCaptor<CrazySupplierRequest> captor = ArgumentCaptor.forClass(CrazySupplierRequest.class);
		verify(crazySupplierClient).search(captor.capture());
		CrazySupplierRequest request = captor.getValue();
		assertThat(request.from()).isEqualTo("MAD"); // normalised (A-007)
		assertThat(request.to()).isEqualTo("LHR");
		assertThat(request.outboundDate()).hasToString("2027-06-01"); // 07:30Z = 09:30 CET
		assertThat(request.inboundDate()).hasToString("2027-06-02");
	}

	@Test
	@DisplayName("FR-101: without dates, today (CET) is used for both legs")
	void supplierRequestDatesDefaultToToday() {
		when(flightService.searchOwn(any())).thenReturn(List.of());
		when(crazySupplierClient.search(any())).thenReturn(List.of());

		enabledService.search(params("MAD", "LHR", null, null, null, null, null));

		ArgumentCaptor<CrazySupplierRequest> captor = ArgumentCaptor.forClass(CrazySupplierRequest.class);
		verify(crazySupplierClient).search(captor.capture());
		// fixed clock: 2027-03-05T12:00Z = 13:00 CET ⇒ 2027-03-05
		assertThat(captor.getValue().outboundDate()).hasToString("2027-03-05");
		assertThat(captor.getValue().inboundDate()).hasToString("2027-03-05");
	}

	@Test
	@DisplayName("FR-104: airline/time filters apply to supplier offers too (AND parity)")
	void supplierOffersAreFilteredInProcess() {
		when(flightService.searchOwn(any())).thenReturn(List.of());
		when(crazySupplierClient.search(any())).thenReturn(List.of(
				offer("BA", "2027-06-01T09:00:00", "2027-06-01T11:00:00"),
				offer("IB", "2027-06-05T09:00:00", "2027-06-05T11:00:00")));

		// airline + departure window: only BA (departs 07:00Z on 06-01) survives
		List<Flight> results = enabledService.search(params("MAD", "LHR", "ba",
				"2027-06-01T00:00:00Z", "2027-06-01T12:00:00Z", null, null));

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getAirline()).isEqualTo("BA");
	}

	@Test
	@DisplayName("FR-105: a malformed offer is skipped, the rest of the results survive")
	void malformedOfferIsSkipped() {
		when(flightService.searchOwn(any()))
				.thenReturn(List.of(ownFlight("Iberia", "MAD", "LHR", "2027-06-01T07:30:00Z",
						"2027-06-01T09:00:00Z")));
		when(crazySupplierClient.search(any())).thenReturn(List.of(
				new CrazySupplierOffer(null, new BigDecimal("90"), new BigDecimal("10"),
						"MAD", "LHR", "2027-06-01T09:00:00", "2027-06-01T11:00:00"),
				offer("BA", "2027-06-01T06:00:00", "2027-06-01T08:00:00")));

		List<Flight> results = enabledService.search(params("MAD", "LHR", null, null, null, null, null));

		assertThat(results).extracting(Flight::getAirline).containsExactly("BA", "Iberia");
	}

	@Test
	@DisplayName("FR-007f: invalid search parameters are rejected before any query")
	void invalidParametersAreRejected() {
		assertThatThrownBy(() -> enabledService.search(params("MA", null, null, null, null, null, null)))
				.isInstanceOf(InvalidFieldException.class);

		assertThatThrownBy(() -> enabledService.search(params(null, null, null,
				"2027-06-10T00:00:00Z", "2027-06-01T00:00:00Z", null, null)))
				.isInstanceOf(InvalidFieldException.class);

		assertThatThrownBy(() -> enabledService.search(params(null, null, null,
				null, null, "2027-06-10T00:00:00Z", "2027-06-01T00:00:00Z")))
				.isInstanceOf(InvalidFieldException.class);

		assertThatThrownBy(() -> enabledService.search(params(null, null, null,
				"yesterday", null, null, null)))
				.isInstanceOf(InvalidFieldException.class);

		verify(crazySupplierClient, never()).search(any());
	}
}
