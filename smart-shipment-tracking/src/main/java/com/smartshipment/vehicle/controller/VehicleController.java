package com.smartshipment.vehicle.controller;

import java.net.URI;
import java.util.List;
import com.smartshipment.vehicle.dto.VehicleRequest;
import com.smartshipment.vehicle.dto.VehicleResponse;
import com.smartshipment.vehicle.service.VehicleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/vehicles")
@Tag(name = "Vehicles", description = "Fleet records and capacity measured in kilograms.")
public class VehicleController {
    private final VehicleService service;
    public VehicleController(VehicleService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "List active vehicles")
    public List<VehicleResponse> findAll() { return service.findAll(); }

    @GetMapping("/{id}")
    @Operation(summary = "Get an active vehicle")
    public VehicleResponse findById(@PathVariable @Positive Long id) { return service.findById(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a vehicle", description = "Registration numbers are unique, including deactivated vehicles. Capacity must be positive with at most two decimal places.")
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody VehicleRequest request) {
        VehicleResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/vehicles/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a vehicle", description = "Capacity cannot fall below the reserved shipment weight of any active trip. Different trips are checked separately.")
    public VehicleResponse update(@PathVariable @Positive Long id, @Valid @RequestBody VehicleRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate a vehicle", description = "Rejected with 409 while the vehicle serves undelivered shipments. Historical links are preserved.")
    public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
