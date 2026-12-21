package com.statestreet.rental.infrastructure.rest;

import static com.statestreet.rental.domain.CarType.VAN;
import static com.statestreet.rental.domain.Reservation.Status.CANCELLED;
import static com.statestreet.rental.domain.Reservation.Status.CONFIRMED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.statestreet.rental.domain.Fleet;
import com.statestreet.rental.infrastructure.rest.dto.AvailabilityResponse;
import com.statestreet.rental.infrastructure.rest.dto.CreateReservationRequest;
import com.statestreet.rental.infrastructure.rest.dto.ReservationResponse;
import io.micronaut.context.annotation.Property;
import io.micronaut.core.type.Argument;
import io.micronaut.http.HttpHeaders;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

// Only 2 vans. Fleet is a stateful singleton, so each test gets a fresh context.
@MicronautTest(rebuildContext = true)
@Property(name = "fleet.cars.SEDAN", value = "0")
@Property(name = "fleet.cars.SUV", value = "0")
@Property(name = "fleet.cars.VAN", value = "2")
class ReservationControllerTest {

  private static final LocalDateTime START = LocalDate.now().plusYears(1).atTime(10, 0);
  private static final CreateReservationRequest THREE_DAY_VAN = new CreateReservationRequest(VAN, START, 3);

  @Inject
  @Client("/")
  HttpClient client;

  @Inject
  Fleet fleet;

  @Test
  void should_create_reservation() {
    var response = reserve(THREE_DAY_VAN);

    var reservation = response.body();
    assertEquals(HttpStatus.CREATED, response.status());
    assertEquals("/reservations/" + reservation.id(), response.header(HttpHeaders.LOCATION));
    assertEquals(fleet.getCars().get(0).getId(), reservation.carId());
    assertEquals(VAN, reservation.carType());
    assertEquals(START, reservation.startAt());
    assertEquals(START.plusDays(3), reservation.endAt());
    assertEquals(CONFIRMED, reservation.status());
    assertNull(reservation.cancelledAt());
  }

  @Test
  void should_answer_conflict_when_no_car_is_available() {
    assertEquals(fleet.getCars().get(0).getId(), reserve(THREE_DAY_VAN).body().carId());
    assertEquals(fleet.getCars().get(1).getId(), reserve(THREE_DAY_VAN).body().carId());

    assertStatus(HttpStatus.CONFLICT, () -> reserve(THREE_DAY_VAN));
  }

  @Test
  void should_answer_bad_request_when_request_body_is_invalid() {
    assertStatus(HttpStatus.BAD_REQUEST, () -> reserve(new CreateReservationRequest(null, START, 3)));
    assertStatus(HttpStatus.BAD_REQUEST, () -> reserve(new CreateReservationRequest(VAN, null, 3)));
    assertStatus(HttpStatus.BAD_REQUEST, () -> reserve(new CreateReservationRequest(VAN, START.minusYears(2), 3)));
    assertStatus(HttpStatus.BAD_REQUEST, () -> reserve(new CreateReservationRequest(VAN, START, 0)));
    assertStatus(HttpStatus.BAD_REQUEST, () -> reserve(new CreateReservationRequest(VAN, START, 366)));
  }

  @Test
  void should_accept_longest_allowed_booking() {
    assertEquals(HttpStatus.CREATED, reserve(new CreateReservationRequest(VAN, START, 365)).status());
  }

  @Test
  void should_answer_bad_request_when_car_type_is_unknown() {
    var body = "{\"carType\":\"TRUCK\",\"start\":\"" + START + "\",\"days\":3}";

    assertStatus(HttpStatus.BAD_REQUEST, () -> client.toBlocking()
        .exchange(HttpRequest.POST("/reservations", body).contentType(MediaType.APPLICATION_JSON)));
    assertStatus(HttpStatus.BAD_REQUEST, () -> client.toBlocking()
        .exchange(HttpRequest.GET("/availability?carType=TRUCK&start=" + START + "&days=3")));
  }

  @Test
  void should_cancel_reservation() {
    var reservation = reserve(THREE_DAY_VAN).body();

    var cancelled = client.toBlocking()
        .retrieve(HttpRequest.DELETE("/reservations/" + reservation.id()), ReservationResponse.class);

    assertEquals(CANCELLED, cancelled.status());
    assertNotNull(cancelled.cancelledAt());
    var stored = client.toBlocking()
        .retrieve(HttpRequest.GET("/reservations/" + reservation.id()), ReservationResponse.class);
    assertEquals(cancelled, stored);
  }

  @Test
  void should_answer_not_found_when_reservation_is_unknown() {
    assertStatus(HttpStatus.NOT_FOUND,
        () -> client.toBlocking().exchange(HttpRequest.GET("/reservations/" + UUID.randomUUID())));
  }

  @Test
  void should_answer_bad_request_when_reservation_id_is_malformed() {
    assertStatus(HttpStatus.BAD_REQUEST,
        () -> client.toBlocking().exchange(HttpRequest.GET("/reservations/not-a-uuid")));
    assertStatus(HttpStatus.BAD_REQUEST,
        () -> client.toBlocking().exchange(HttpRequest.DELETE("/reservations/not-a-uuid")));
  }

  @Test
  void should_list_all_reservations() {
    var first = reserve(THREE_DAY_VAN).body();
    var second = reserve(THREE_DAY_VAN).body();

    assertEquals(Set.of(first, second), Set.copyOf(reservations("")));
  }

  @Test
  void should_list_reservations_of_one_type() {
    var first = reserve(THREE_DAY_VAN).body();
    var second = reserve(THREE_DAY_VAN).body();

    assertEquals(Set.of(first, second), Set.copyOf(reservations("?carType=VAN")));
    assertEquals(List.of(), reservations("?carType=SEDAN"));
  }

  @Test
  void should_report_availability() {
    assertEquals(new AvailabilityResponse(VAN, START, 3, 2), availability());

    reserve(THREE_DAY_VAN);

    assertEquals(new AvailabilityResponse(VAN, START, 3, 1), availability());
  }

  private HttpResponse<ReservationResponse> reserve(CreateReservationRequest body) {
    return client.toBlocking().exchange(HttpRequest.POST("/reservations", body), ReservationResponse.class);
  }

  private List<ReservationResponse> reservations(String query) {
    return client.toBlocking()
        .retrieve(HttpRequest.GET("/reservations" + query), Argument.listOf(ReservationResponse.class));
  }

  private AvailabilityResponse availability() {
    return client.toBlocking().retrieve(
        HttpRequest.GET("/availability?carType=VAN&start=" + START + "&days=3"), AvailabilityResponse.class);
  }

  private static void assertStatus(HttpStatus expected, Executable request) {
    var error = assertThrows(HttpClientResponseException.class, request);
    assertEquals(expected, error.getStatus());
  }
}
