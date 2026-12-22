package com.statestreet.rental.infrastructure.rest;

import com.statestreet.rental.domain.CarType;
import com.statestreet.rental.domain.Fleet;
import com.statestreet.rental.domain.exception.CarUnavailableException;
import com.statestreet.rental.domain.exception.ReservationNotFoundException;
import com.statestreet.rental.infrastructure.rest.dto.ApiError;
import com.statestreet.rental.infrastructure.rest.dto.AvailabilityResponse;
import com.statestreet.rental.infrastructure.rest.dto.CreateReservationRequest;
import com.statestreet.rental.infrastructure.rest.dto.ReservationResponse;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Delete;
import io.micronaut.http.annotation.Error;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Controller
@ExecuteOn(TaskExecutors.VIRTUAL)
@RequiredArgsConstructor
public class ReservationController {
  private final Fleet fleet;
  private final ReservationMapper mapper;

  @Post("/reservations")
  public HttpResponse<ReservationResponse> reserve(@Valid @Body CreateReservationRequest request) {
    var reservation = fleet.reserve(request.carType(), request.start(), request.days());
    return HttpResponse.created(
        mapper.toResponse(reservation), URI.create("/reservations/" + reservation.getId()));
  }

  @Get("/reservations")
  public List<ReservationResponse> findAll(@QueryValue @Nullable CarType carType) {
    var reservations = carType == null ? fleet.findAll() : fleet.findAll(carType);
    return reservations.stream().map(mapper::toResponse).toList();
  }

  @Get("/reservations/{id}")
  public ReservationResponse find(UUID id) {
    return mapper.toResponse(fleet.find(id));
  }

  @Delete("/reservations/{id}")
  public ReservationResponse cancel(UUID id) {
    return mapper.toResponse(fleet.cancel(id));
  }

  @Get("/availability")
  public AvailabilityResponse availability(
      @QueryValue CarType carType, @QueryValue LocalDateTime start, @QueryValue @Min(1) @Max(365) int days) {
    return new AvailabilityResponse(carType, start, days, fleet.availableCars(carType, start, days));
  }

  @Error(exception = CarUnavailableException.class)
  public HttpResponse<ApiError> carUnavailable(CarUnavailableException e) {
    log.info("Refused: {}", e.getMessage());
    return HttpResponse.status(HttpStatus.CONFLICT).body(new ApiError(e.getMessage()));
  }

  @Error(exception = ReservationNotFoundException.class)
  public HttpResponse<ApiError> reservationNotFound(ReservationNotFoundException e) {
    return HttpResponse.notFound(new ApiError(e.getMessage()));
  }
}
