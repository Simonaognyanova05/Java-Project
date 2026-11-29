package com.smartshipment.vehicle.mapper;

import java.util.Locale;
import com.smartshipment.vehicle.dto.VehicleRequest;
import com.smartshipment.vehicle.dto.VehicleResponse;
import com.smartshipment.vehicle.entity.Vehicle;
import org.springframework.stereotype.Component;

@Component
public class VehicleMapper {
    public Vehicle toEntity(VehicleRequest request) {
        Vehicle vehicle = new Vehicle(request.registrationNumber().trim().toUpperCase(Locale.ROOT), request.capacityKg());
        updateEntity(vehicle, request);
        return vehicle;
    }

    public void updateEntity(Vehicle vehicle, VehicleRequest request) {
        vehicle.setRegistrationNumber(request.registrationNumber().trim().toUpperCase(Locale.ROOT));
        vehicle.setCapacityKg(request.capacityKg());
        vehicle.setMake(optional(request.make()));
        vehicle.setModel(optional(request.model()));
        vehicle.setVehicleType(optional(request.vehicleType()));
    }

    private String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public VehicleResponse toResponse(Vehicle vehicle) {
        return new VehicleResponse(vehicle.getId(), vehicle.getRegistrationNumber(), vehicle.getCapacityKg(),
                vehicle.getMake(), vehicle.getModel(), vehicle.getVehicleType());
    }
}
