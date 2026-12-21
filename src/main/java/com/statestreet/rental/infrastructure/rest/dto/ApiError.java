package com.statestreet.rental.infrastructure.rest.dto;

import io.micronaut.serde.annotation.Serdeable;

@Serdeable
public record ApiError(String message) {
}
