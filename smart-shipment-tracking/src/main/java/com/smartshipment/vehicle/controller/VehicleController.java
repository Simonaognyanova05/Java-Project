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

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {
    private final VehicleService service;
    public VehicleController(VehicleService service) { this.service = service; }

    @GetMapping
    public List<VehicleResponse> findAll() { return service.findAll(); }

    @GetMapping("/{id}")
    public VehicleResponse findById(@PathVariable @Positive Long id) { return service.findById(id); }

    @PostMapping
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody VehicleRequest request) {
        VehicleResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/vehicles/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public VehicleResponse update(@PathVariable @Positive Long id, @Valid @RequestBody VehicleRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
