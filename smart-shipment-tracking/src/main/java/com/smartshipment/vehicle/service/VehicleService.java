package com.smartshipment.vehicle.service;

import java.util.List;
import java.math.BigDecimal;
import com.smartshipment.logging.TransactionLog;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.vehicle.dto.VehicleRequest;
import com.smartshipment.vehicle.dto.VehicleResponse;
import com.smartshipment.vehicle.entity.Vehicle;
import com.smartshipment.vehicle.mapper.VehicleMapper;
import com.smartshipment.vehicle.repository.VehicleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
@Validated
@Transactional(isolation = Isolation.READ_COMMITTED)
public class VehicleService {
    private static final Logger log = LoggerFactory.getLogger(VehicleService.class);

    private final VehicleRepository vehicles;
    private final ShipmentRepository shipments;
    private final VehicleMapper mapper;

    public VehicleService(VehicleRepository vehicles, ShipmentRepository shipments, VehicleMapper mapper) {
        this.vehicles = vehicles;
        this.shipments = shipments;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> findAll() {
        return vehicles.findAllByDeletedFalseOrderByIdAsc().stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse findById(@NotNull @Positive Long id) {
        return mapper.toResponse(vehicles.findByIdAndDeletedFalse(id).orElseThrow(this::notFound));
    }

    public VehicleResponse create(@NotNull @Valid VehicleRequest request) {
        checkUnique(request, 0L);
        return save(mapper.toEntity(request));
    }

    public VehicleResponse update(@NotNull @Positive Long id, @NotNull @Valid VehicleRequest request) {
        // Taking a trip lock here would reverse assignment's trip -> vehicle order.
        Vehicle vehicle = vehicles.findActiveForUpdate(id).orElseThrow(this::notFound);
        checkUnique(request, id);
        if (!shipments.findOverCapacityTripIds(id, request.capacityKg()).isEmpty()) {
            throw conflict("Vehicle capacity is lower than the weight reserved by an active trip");
        }
        BigDecimal previousCapacity = vehicle.getCapacityKg();
        mapper.updateEntity(vehicle, request);
        VehicleResponse updated = save(vehicle);
        if (previousCapacity.compareTo(updated.capacityKg()) != 0) {
            TransactionLog.afterCommit(() -> log.info(
                    "Vehicle capacity changed: vehicleId={}, fromKg={}, toKg={}", id, previousCapacity, updated.capacityKg()));
        }
        return updated;
    }

    public void delete(@NotNull @Positive Long id) {
        Vehicle vehicle = vehicles.findActiveForUpdate(id).orElseThrow(this::notFound);
        if (shipments.existsByTripVehicleIdAndStatusNot(id, ShipmentStatus.DELIVERED)) {
            throw conflict("Vehicle has undelivered shipments; move them to another vehicle before deactivation");
        }
        vehicle.setDeleted(true);
        TransactionLog.afterCommit(() -> log.info("Vehicle deactivated: vehicleId={}", id));
    }

    private void checkUnique(VehicleRequest request, Long id) {
        if (vehicles.existsByRegistrationNumberIgnoreCaseAndIdNot(request.registrationNumber().trim(), id)) {
            throw conflict("Registration number already exists");
        }
    }

    private VehicleResponse save(Vehicle vehicle) {
        try {
            return mapper.toResponse(vehicles.saveAndFlush(vehicle));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration number already exists", exception);
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Active vehicle not found");
    }

    private ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }
}
