package com.statestreet.rental.infrastructure.rest;

import com.statestreet.rental.domain.Reservation;
import com.statestreet.rental.infrastructure.rest.dto.ReservationResponse;
import io.micronaut.context.annotation.Mapper;
import io.micronaut.context.annotation.Mapper.Mapping;
import jakarta.inject.Singleton;

@Singleton
public interface ReservationMapper {

  @Mapper({
      @Mapping(to = "carId", from = "#{reservation.car.id}"),
      @Mapping(to = "carType", from = "#{reservation.car.carType}"),
      @Mapping(to = "startAt", from = "#{reservation.period.start}"),
      @Mapping(to = "endAt", from = "#{reservation.period.end}")
  })
  ReservationResponse toResponse(Reservation reservation);
}
