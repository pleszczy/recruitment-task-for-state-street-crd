package com.statestreet.rental.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

@Getter
@ToString
@RequiredArgsConstructor
public class Car {
  private final UUID id;
  private final CarType carType;
  @Getter(AccessLevel.NONE)
  @ToString.Exclude
  private final List<Reservation> reservations = new ArrayList<>();

  // synchronized is safe on virtual threads: since JDK 24 (JEP 491) waiting on it no longer pins the carrier thread
  synchronized Optional<Reservation> tryBook(Period period) {
    if (!isFreeFor(period)) {
      return Optional.empty();
    }
    var reservation = new Reservation(this, period);
    reservations.add(reservation);
    return Optional.of(reservation);
  }

  synchronized boolean isFreeFor(Period period) {
    return reservations.stream().noneMatch(reservation -> reservation.getPeriod().overlaps(period));
  }

  synchronized void cancel(Reservation reservation) {
    if (reservations.remove(reservation)) {
      reservation.cancel();
    }
  }
}
