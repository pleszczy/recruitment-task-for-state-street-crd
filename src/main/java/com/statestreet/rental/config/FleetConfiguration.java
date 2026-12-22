package com.statestreet.rental.config;

import com.statestreet.rental.domain.Car;
import com.statestreet.rental.domain.CarType;
import com.statestreet.rental.domain.Fleet;
import com.statestreet.rental.props.FleetProperties;
import io.micronaut.context.annotation.Context;
import io.micronaut.context.annotation.Factory;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Factory
public class FleetConfiguration {

  @Context
  public Fleet buildCarFleet(FleetProperties properties) {
    log.info("Building fleet of {} cars", properties.cars());
    return new Fleet(buildCars(properties.cars()));
  }

  private List<Car> buildCars(Map<CarType, Integer> carCountByType) {
    return carCountByType.entrySet().stream()
        .flatMap(it -> buildCarsOfType(it.getKey(), it.getValue()))
        .toList();
  }

  private Stream<Car> buildCarsOfType(CarType carType, int count) {
    return Stream.generate(() -> new Car(UUID.randomUUID(), carType)).limit(count);
  }
}
