package com.statestreet.rental.domain;

import static com.statestreet.rental.domain.CarType.SEDAN;
import static com.statestreet.rental.domain.CarType.SUV;
import static com.statestreet.rental.domain.CarType.VAN;
import static com.statestreet.rental.domain.Reservation.Status.CANCELLED;
import static com.statestreet.rental.domain.Reservation.Status.CONFIRMED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.statestreet.rental.config.FleetConfiguration;
import com.statestreet.rental.props.FleetProperties;
import com.statestreet.rental.domain.exception.CarUnavailableException;
import com.statestreet.rental.domain.exception.ReservationNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class FleetTest {

  @Test
  void should_reserve_car_of_requested_type_from_requested_time_for_requested_days() {
    var fleet = fleetOf(1, 1, 1);

    var reservation = fleet.reserve(SUV, jan(10), 3);

    assertEquals(SUV, reservation.getCar().getCarType());
    assertEquals(jan(10), reservation.getPeriod().start());
    assertEquals(jan(13), reservation.getPeriod().end());
    assertEquals(CONFIRMED, reservation.getStatus());
    assertSame(reservation, fleet.find(reservation.getId()));
  }

  @ParameterizedTest
  @EnumSource(CarType.class)
  void should_reserve_every_car_type(CarType carType) {
    var fleet = fleetOf(1, 1, 1);

    assertEquals(carType, fleet.reserve(carType, jan(10), 1).getCar().getCarType());
  }

  @Test
  void should_give_overlapping_reservations_different_cars_until_every_car_is_out() {
    var fleet = fleetOf(0, 2, 0);
    var first = fleet.reserve(SUV, jan(10), 3);
    var second = fleet.reserve(SUV, jan(11), 3);

    assertNotSame(first.getCar(), second.getCar());
    assertThrows(CarUnavailableException.class, () -> fleet.reserve(SUV, jan(12), 1));
  }

  @Test
  void should_keep_other_types_available_when_one_type_is_fully_booked() {
    var fleet = fleetOf(1, 1, 1);
    fleet.reserve(SUV, jan(10), 3);

    assertThrows(CarUnavailableException.class, () -> fleet.reserve(SUV, jan(10), 3));
    fleet.reserve(SEDAN, jan(10), 3);
    fleet.reserve(VAN, jan(10), 3);
  }

  @Test
  void should_share_one_car_when_reservations_do_not_overlap() {
    var fleet = fleetOf(0, 1, 0);

    fleet.reserve(SUV, jan(10), 3);
    fleet.reserve(SUV, jan(13), 3); // picked up when the first one is returned
    fleet.reserve(SUV, jan(1), 9); // returned when the first one is picked up
  }

  @Test
  void should_reject_reservation_when_type_has_no_cars() {
    var fleet = fleetOf(1, 0, 1);

    assertThrows(CarUnavailableException.class, () -> fleet.reserve(SUV, jan(10), 1));
  }

  @Test
  void should_have_no_cars_when_type_is_missing_from_configuration() {
    var fleet = new FleetConfiguration().buildCarFleet(new FleetProperties(Map.of(SUV, 1)));

    assertThrows(CarUnavailableException.class, () -> fleet.reserve(VAN, jan(10), 1));
    assertEquals(0, fleet.availableCars(VAN, jan(10), 1));
  }

  @Test
  void should_free_car_for_its_period_when_cancelled() {
    var fleet = fleetOf(0, 1, 0);
    var reservation = fleet.reserve(SUV, jan(10), 3);

    var cancelled = fleet.cancel(reservation.getId());

    assertEquals(CANCELLED, cancelled.getStatus());
    assertSame(cancelled, fleet.find(reservation.getId()));
    fleet.reserve(SUV, jan(10), 3);
  }

  @Test
  void should_record_cancellation_time_when_cancelled() {
    var fleet = fleetOf(0, 1, 0);
    var reservation = fleet.reserve(SUV, jan(10), 3);
    assertNull(reservation.getCancelledAt());

    var before = LocalDateTime.now();
    var cancelledAt = fleet.cancel(reservation.getId()).getCancelledAt();

    assertFalse(cancelledAt.isBefore(before));
    assertFalse(cancelledAt.isAfter(LocalDateTime.now()));
  }

  @Test
  void should_free_car_once_when_cancelled_twice() {
    var fleet = fleetOf(0, 1, 0);
    var reservation = fleet.reserve(SUV, jan(10), 3);

    fleet.cancel(reservation.getId());
    fleet.cancel(reservation.getId());

    fleet.reserve(SUV, jan(10), 3);
    assertThrows(CarUnavailableException.class, () -> fleet.reserve(SUV, jan(10), 3));
  }

  @Test
  void should_fail_when_cancelling_unknown_reservation() {
    var fleet = fleetOf(1, 1, 1);

    assertThrows(ReservationNotFoundException.class, () -> fleet.cancel(UUID.randomUUID()));
  }

  @Test
  void should_find_all_reservations_of_a_type() {
    var fleet = fleetOf(1, 1, 1);
    var suv = fleet.reserve(SUV, jan(10), 3);
    fleet.reserve(VAN, jan(10), 3);

    assertEquals(List.of(suv), fleet.findAll(SUV));
  }

  @Test
  void should_count_cars_free_for_the_whole_period() {
    var fleet = fleetOf(0, 3, 0);
    fleet.reserve(SUV, jan(10), 2); // Jan 10-12
    fleet.reserve(SUV, jan(11), 2); // Jan 11-13

    assertEquals(1, fleet.availableCars(SUV, jan(10), 3));
    assertEquals(2, fleet.availableCars(SUV, jan(12), 1));
    assertEquals(3, fleet.availableCars(SUV, jan(13), 1));
  }

  private static Fleet fleetOf(int sedans, int suvs, int vans) {
    return new FleetConfiguration().buildCarFleet(new FleetProperties(Map.of(SEDAN, sedans, SUV, suvs, VAN, vans)));
  }

  private static LocalDateTime jan(int day) {
    return LocalDateTime.of(2027, 1, day, 10, 0);
  }
}
