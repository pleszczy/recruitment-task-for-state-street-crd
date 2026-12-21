package com.statestreet.rental.domain.exception;

import java.util.UUID;

public class ReservationNotFoundException extends RuntimeException {

  public ReservationNotFoundException(UUID id) {
    super("Reservation " + id + " not found");
  }
}
