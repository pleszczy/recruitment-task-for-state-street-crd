package com.statestreet.rental.domain;

import com.statestreet.rental.domain.exception.CarUnavailableException;
import com.statestreet.rental.domain.exception.ReservationNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class Fleet {
  @Getter
  private final List<Car> cars;
  private final Map<UUID, Reservation> reservations = new ConcurrentHashMap<>();

  public Reservation reserve(CarType carType, LocalDateTime start, int days) {
    var period = Period.of(start, days);
    var reservation = bookFirstFreeCar(carType, period)
        .orElseThrow(() -> new CarUnavailableException(carType, period.start(), period.end()));
    reservations.put(reservation.getId(), reservation);
    log.info("Reserved {}", reservation);
    return reservation;
  }

  public Reservation cancel(UUID id) {
    var reservation = find(id);
    reservation.getCar().cancel(reservation);
    log.info("Cancelled {}", reservation);
    return reservation;
  }

  public Reservation find(UUID id) {
    return Optional.ofNullable(reservations.get(id)).orElseThrow(() -> new ReservationNotFoundException(id));
  }

  public List<Reservation> findAll() {
    return List.copyOf(reservations.values());
  }

  public List<Reservation> findAll(CarType carType) {
    return reservations.values().stream().filter(reservation -> reservation.getCar().getCarType() == carType).toList();
  }

  public int availableCars(CarType carType, LocalDateTime start, int days) {
    var period = Period.of(start, days);
    return (int) carsOf(carType).filter(car -> car.isFreeFor(period)).count();
  }

  // Lazy: cars are asked in fleet order, and the first one that accepts ends the search
  private Optional<Reservation> bookFirstFreeCar(CarType carType, Period period) {
    return carsOf(carType).flatMap(car -> car.tryBook(period).stream()).findFirst();
  }

  private Stream<Car> carsOf(CarType carType) {
    return cars.stream().filter(car -> car.getCarType() == carType);
  }
}
