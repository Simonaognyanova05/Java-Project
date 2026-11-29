package com.smartshipment.vehicle.dto;

import java.math.BigDecimal;
import jakarta.validation.constraints.*;

public record VehicleRequest(
        @NotBlank @Size(max = 30) String registrationNumber,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 2) BigDecimal capacityKg,
        @Size(max = 80) String make,
        @Size(max = 80) String model,
        @Size(max = 40) String vehicleType) {
}
