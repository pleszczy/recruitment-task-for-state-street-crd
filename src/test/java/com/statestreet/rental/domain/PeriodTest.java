package com.statestreet.rental.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class PeriodTest {

  @Test
  void should_end_given_number_of_days_after_start() {
    assertEquals(jan(13), Period.of(jan(10), 3).end());
  }

  @Test
  void should_overlap_when_periods_share_time() {
    assertTrue(Period.of(jan(10), 3).overlaps(Period.of(jan(12), 2)));
    assertTrue(Period.of(jan(12), 2).overlaps(Period.of(jan(10), 3)));
  }

  @Test
  void should_overlap_when_period_is_inside_another() {
    assertTrue(Period.of(jan(10), 10).overlaps(Period.of(jan(12), 1)));
  }

  @Test
  void should_not_overlap_when_periods_are_back_to_back() {
    assertFalse(Period.of(jan(10), 3).overlaps(Period.of(jan(13), 2)));
    assertFalse(Period.of(jan(13), 2).overlaps(Period.of(jan(10), 3)));
  }

  private static LocalDateTime jan(int day) {
    return LocalDateTime.of(2027, 1, day, 10, 0);
  }
}
