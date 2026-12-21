package com.statestreet.rental.config;

import static com.statestreet.rental.domain.CarType.SEDAN;
import static com.statestreet.rental.domain.CarType.VAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.statestreet.rental.props.FleetProperties;
import com.statestreet.rental.domain.exception.CarUnavailableException;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FleetConfigurationTest {

  private static final LocalDateTime START = LocalDateTime.of(2027, 1, 10, 10, 0);

  @Test
  void should_build_configured_number_of_cars_of_each_type_with_unique_ids() {
    var fleet = new FleetConfiguration().buildCarFleet(new FleetProperties(Map.of(VAN, 1, SEDAN, 2)));

    var sedan1 = fleet.reserve(SEDAN, START, 1);
    var sedan2 = fleet.reserve(SEDAN, START, 1);
    var van = fleet.reserve(VAN, START, 1);

    assertThrows(CarUnavailableException.class, () -> fleet.reserve(SEDAN, START, 1));
    assertThrows(CarUnavailableException.class, () -> fleet.reserve(VAN, START, 1));
    var sedans = fleet.getCars().stream().filter(car -> car.getCarType() == SEDAN).toList();
    var vans = fleet.getCars().stream().filter(car -> car.getCarType() == VAN).toList();
    assertEquals(sedans.get(0).getId(), sedan1.getCar().getId());
    assertEquals(sedans.get(1).getId(), sedan2.getCar().getId());
    assertEquals(vans.get(0).getId(), van.getCar().getId());
  }
}
