package com.statestreet.rental.infrastructure.rest.dto;

import com.statestreet.rental.domain.CarType;
import io.micronaut.serde.annotation.Serdeable;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

@Serdeable
public record CreateReservationRequest(
    @NotNull CarType carType,
    @NotNull @FutureOrPresent LocalDateTime start,
    @Min(1) @Max(365) int days) {
}
