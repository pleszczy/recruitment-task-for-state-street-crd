package com.statestreet.rental.infrastructure.rest.dto;

import com.statestreet.rental.domain.CarType;
import io.micronaut.serde.annotation.Serdeable;
import java.time.LocalDateTime;

@Serdeable
public record AvailabilityResponse(CarType carType, LocalDateTime start, int days, int availableCars) {
}
