package com.smartshipment.shipment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import com.smartshipment.employee.entity.Employee;
import com.smartshipment.employee.repository.EmployeeRepository;
import com.smartshipment.logging.TransactionLog;
import com.smartshipment.shipment.dto.ShipmentAssignmentResponse;
import com.smartshipment.shipment.entity.Shipment;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.tracking.entity.TrackingEvent;
import com.smartshipment.tracking.repository.TrackingEventRepository;
import com.smartshipment.trip.entity.Trip;
import com.smartshipment.trip.repository.TripRepository;
import com.smartshipment.vehicle.entity.Vehicle;
import com.smartshipment.vehicle.repository.VehicleRepository;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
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
public class ShipmentLoadingService {
    private static final Logger log = LoggerFactory.getLogger(ShipmentLoadingService.class);

    private final ShipmentRepository shipments;
    private final TripRepository trips;
    private final EmployeeRepository employees;
    private final TrackingEventRepository events;
    private final Clock clock;
    private final VehicleRepository vehicles;

    public ShipmentLoadingService(ShipmentRepository shipments, TripRepository trips,
            EmployeeRepository employees, TrackingEventRepository events, Clock clock, VehicleRepository vehicles) {
        this.shipments = shipments;
        this.trips = trips;
        this.employees = employees;
        this.events = events;
        this.clock = clock;
        this.vehicles = vehicles;
    }

    public ShipmentAssignmentResponse load(@NotNull @Positive Long shipmentId,
            @NotNull @Positive Long employeeId, @NotNull @PositiveOrZero Long expectedVersion) {
        // Lock order: shipment -> trip -> vehicle -> employee.
        Shipment shipment = shipments.findForUpdate(shipmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment not found"));
        if (!Objects.equals(shipment.getVersion(), expectedVersion)) {
            throw conflict("Shipment was modified; reload it before loading");
        }
        if (shipment.getStatus() != ShipmentStatus.ACCEPTED) {
            throw conflict("Only ACCEPTED shipments can be loaded");
        }
        if (shipment.getTrip() == null) {
            throw conflict("Shipment must have an assigned trip");
        }
        Trip trip = trips.findByIdForUpdate(shipment.getTrip().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip not found"));
        if (trip.isDeleted() || trip.getVehicle() == null) {
            throw conflict("Loading requires an active trip and vehicle");
        }
        Vehicle vehicle = vehicles.findActiveForUpdate(trip.getVehicle().getId())
                .orElseThrow(() -> conflict("Loading requires an active trip and vehicle"));
        // Assignment already reserves weight, so loading must not add it again.
        if (shipments.totalAssignedWeight(trip.getId()).compareTo(vehicle.getCapacityKg()) > 0) {
            throw conflict("Trip capacity is exceeded");
        }
        Employee employee = employees.findActiveForUpdate(employeeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active employee not found"));
        shipment.markLoaded();
        events.saveAndFlush(new TrackingEvent(shipment, ShipmentStatus.ACCEPTED, ShipmentStatus.LOADED,
                Instant.now(clock), employee));
        Long tripId = trip.getId();
        TransactionLog.afterCommit(() -> log.info(
                "Shipment loaded: shipmentId={}, tripId={}, employeeId={}", shipmentId, tripId, employeeId));
        return ShipmentAssignmentResponse.from(shipment);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
