package com.statestreet.rental.domain;

import java.time.LocalDateTime;

public record Period(LocalDateTime start, LocalDateTime end) {
  public static Period of(LocalDateTime start, int days) {
    return new Period(start, start.plusDays(days));
  }

  // [start, end): a car returned at 10:00 can go out again at 10:00
  public boolean overlaps(Period other) {
    return start.isBefore(other.end) && other.start.isBefore(end);
  }
}
