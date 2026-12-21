package com.statestreet.rental.domain;

import static com.statestreet.rental.domain.CarType.SUV;
import static java.util.stream.Collectors.groupingBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.statestreet.rental.config.FleetConfiguration;
import com.statestreet.rental.props.FleetProperties;
import com.statestreet.rental.domain.exception.CarUnavailableException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.RepeatedTest;

class FleetConcurrencyTest {

  private static final int REQUESTS = 100;

  @RepeatedTest(10)
  void should_never_overbook_when_concurrent_requests_compete_for_last_cars() {
    var fleet = suvs(5);

    var requests = sendConcurrently(i -> fleet.reserve(SUV, jan(10), 3));

    var reserved = succeeded(requests);
    assertEquals(5, reserved.size());
    assertEquals(5, reserved.stream().map(r -> r.getCar().getId()).distinct().count());
    requests.stream()
        .filter(r -> r.state() == Future.State.FAILED)
        .forEach(r -> assertInstanceOf(CarUnavailableException.class, r.exceptionNow()));
    assertEquals(0, fleet.availableCars(SUV, jan(10), 3));
  }

  @RepeatedTest(10)
  void should_never_double_book_a_car_when_concurrent_requests_overlap() {
    var fleet = suvs(2);

    var requests = sendConcurrently(i -> fleet.reserve(SUV, startOf(i), daysOf(i)));

    // there are no cancels, so the cars that were busy when a request was refused are still busy
    IntStream.range(0, REQUESTS)
        .filter(i -> requests.get(i).state() == Future.State.FAILED)
        .forEach(i -> assertEquals(0, fleet.availableCars(SUV, startOf(i), daysOf(i))));
    succeeded(requests).stream()
        .collect(groupingBy(r -> r.getCar().getId()))
        .values()
        .forEach(onOneCar -> {
          for (var a : onOneCar) {
            for (var b : onOneCar) {
              if (a != b) {
                assertFalse(a.getPeriod().overlaps(b.getPeriod()), a.getPeriod() + " / " + b.getPeriod());
              }
            }
          }
        });
  }

  private static List<Future<Reservation>> sendConcurrently(IntFunction<Reservation> request) {
    var startGate = new CountDownLatch(1);
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var requests = IntStream.range(0, REQUESTS)
          .mapToObj(i -> executor.submit(() -> {
            startGate.await();
            return request.apply(i);
          }))
          .toList();
      startGate.countDown();
      return requests;
    } // close() waits for every request to finish
  }

  private static List<Reservation> succeeded(List<Future<Reservation>> requests) {
    return requests.stream()
        .filter(r -> r.state() == Future.State.SUCCESS)
        .map(Future::resultNow)
        .toList();
  }

  private static Fleet suvs(int count) {
    return new FleetConfiguration().buildCarFleet(new FleetProperties(Map.of(SUV, count)));
  }

  private static LocalDateTime startOf(int request) {
    return jan(1 + request % 10);
  }

  private static int daysOf(int request) {
    return 1 + request % 3;
  }

  private static LocalDateTime jan(int day) {
    return LocalDateTime.of(2027, 1, day, 10, 0);
  }
}
