package com.statestreet.rental.infrastructure.rest.dto;

import com.statestreet.rental.domain.CarType;
import com.statestreet.rental.domain.Reservation;
import io.micronaut.serde.annotation.Serdeable;
import java.time.LocalDateTime;
import java.util.UUID;

@Serdeable
public record ReservationResponse(
    UUID id,
    UUID carId,
    CarType carType,
    LocalDateTime startAt,
    LocalDateTime endAt,
    Reservation.Status status,
    LocalDateTime cancelledAt) {
}
