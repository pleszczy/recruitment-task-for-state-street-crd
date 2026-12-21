package com.statestreet.rental.domain;

import io.micronaut.core.annotation.Introspected;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

@Introspected
@Getter
@ToString
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class Reservation {
  private final UUID id = UUID.randomUUID();
  private final Car car;
  private final Period period;
  private volatile Status status = Status.CONFIRMED;
  private volatile LocalDateTime cancelledAt;

  void cancel() {
    cancelledAt = LocalDateTime.now();
    status = Status.CANCELLED;
  }

  public enum Status {
    CONFIRMED,
    CANCELLED
  }
}
