package com.statestreet.rental.props;

import com.statestreet.rental.domain.CarType;
import io.micronaut.context.annotation.ConfigurationProperties;
import java.util.Map;

@ConfigurationProperties("fleet")
public record FleetProperties(Map<CarType, Integer> cars) {
}
