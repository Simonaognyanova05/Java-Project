package com.smartshipment.shipment.dto;

import com.smartshipment.shipment.entity.ShipmentStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import io.swagger.v3.oas.annotations.media.Schema;

public record ShipmentStatusRequest(
		@NotNull ShipmentStatus status,
		@Schema(description = "ID of the active employee recording this change.", example = "1")
		@NotNull @Positive Long employeeId,
		@Schema(description = "Shipment version from the latest read. A stale version returns 409.", example = "0")
		@NotNull @PositiveOrZero Long expectedVersion) {
}
