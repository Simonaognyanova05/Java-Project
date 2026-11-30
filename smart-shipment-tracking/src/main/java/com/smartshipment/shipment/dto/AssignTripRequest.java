package com.smartshipment.shipment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import io.swagger.v3.oas.annotations.media.Schema;

public record AssignTripRequest(@NotNull @Positive Long tripId,
        @Schema(description = "Current shipment version from the latest read. Stale versions return 409.", example = "0")
        @NotNull @PositiveOrZero Long expectedVersion) {
}
