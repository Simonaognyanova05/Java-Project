package com.smartshipment.trip.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import io.swagger.v3.oas.annotations.media.Schema;

public record TripRequest(
        @NotBlank @Size(max = 255) String origin,
        @NotBlank @Size(max = 255) String destination,
        @NotNull Instant departureAt,
        @NotNull Instant expectedArrivalAt,
        @NotNull @Positive Long vehicleId,
        @Schema(description = "Omit on create. Required on update: use the version from the latest TripResponse.", example = "0")
        @PositiveOrZero Long expectedVersion) {

    @JsonIgnore
    @AssertTrue(message = "Expected arrival must be after departure")
    public boolean isScheduleValid() {
        return departureAt == null || expectedArrivalAt == null
                || departureAt.isBefore(expectedArrivalAt);
    }
}
