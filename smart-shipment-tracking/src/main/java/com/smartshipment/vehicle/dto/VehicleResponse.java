package com.smartshipment.vehicle.dto;

import java.math.BigDecimal;

public record VehicleResponse(Long id, String registrationNumber, BigDecimal capacityKg,
        String make, String model, String vehicleType) {
}
