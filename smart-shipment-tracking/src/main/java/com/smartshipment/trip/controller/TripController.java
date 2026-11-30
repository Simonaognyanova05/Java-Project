package com.smartshipment.trip.controller;

import java.net.URI;
import java.util.List;

import com.smartshipment.trip.dto.TripRequest;
import com.smartshipment.trip.dto.TripResponse;
import com.smartshipment.trip.service.TripService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/trips")
@Tag(name = "Trips", description = "Transport schedules, active vehicles, and crew membership.")
public class TripController {
    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping
    @Operation(summary = "List active trips")
    public List<TripResponse> findAll() {
        return tripService.findAll();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an active trip")
    public TripResponse findById(@PathVariable @Positive Long id) {
        return tripService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a trip", description = "An active vehicle is required; arrival must follow departure. Omit expectedVersion on create.")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    public ResponseEntity<TripResponse> create(@Valid @RequestBody TripRequest request) {
        TripResponse created = tripService.create(request);
        return ResponseEntity.created(URI.create("/api/trips/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a trip", description = "Send expectedVersion from the latest read. The selected vehicle must fit the trip's reserved weight.")
    public TripResponse update(@PathVariable @Positive Long id, @Valid @RequestBody TripRequest request) {
        return tripService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate a trip", description = "A trip with undelivered shipments returns 409. Records and crew history are retained.")
    public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        tripService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/employees/{employeeId}")
    @Operation(summary = "Add an employee to the crew", description = "Accepts active employees only. Repeating an existing membership is idempotent.")
    public TripResponse addEmployee(@PathVariable @Positive Long id,
            @PathVariable @Positive Long employeeId) {
        return tripService.addEmployee(id, employeeId);
    }

    @DeleteMapping("/{id}/employees/{employeeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove an employee from the crew", description = "Removes only the membership, not the employee. Existing inactive employees can also be removed.")
    public ResponseEntity<Void> removeEmployee(@PathVariable @Positive Long id,
            @PathVariable @Positive Long employeeId) {
        tripService.removeEmployee(id, employeeId);
        return ResponseEntity.noContent().build();
    }
}
