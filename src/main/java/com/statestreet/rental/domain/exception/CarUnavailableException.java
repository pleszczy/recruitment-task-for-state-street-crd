package com.statestreet.rental.domain.exception;

import com.statestreet.rental.domain.CarType;
import java.time.LocalDateTime;

public class CarUnavailableException extends RuntimeException {

  public CarUnavailableException(CarType carType, LocalDateTime start, LocalDateTime end) {
    super("No " + carType + " available from " + start + " to " + end);
  }
}
