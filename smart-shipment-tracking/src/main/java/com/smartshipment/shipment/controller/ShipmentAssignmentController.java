package com.smartshipment.shipment.controller;

import java.util.List;
import com.smartshipment.shipment.dto.AssignTripRequest;
import com.smartshipment.shipment.dto.ShipmentAssignmentResponse;
import com.smartshipment.shipment.service.ShipmentAssignmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Shipment assignments", description = "Transactional capacity reservation and trip assignment.")
public class ShipmentAssignmentController {
    private final ShipmentAssignmentService service;

    public ShipmentAssignmentController(ShipmentAssignmentService service) {
        this.service = service;
    }

    @PutMapping("/api/shipments/{id}/trip")
    @Operation(summary = "Assign or change a shipment's trip", description = """
            Only CREATED or ACCEPTED shipments can change trips.
            Assigned weight reserves capacity. Send the latest expectedVersion.
            Insufficient capacity or stale data returns 409 and keeps the old assignment.
            """)
    public ShipmentAssignmentResponse assign(@PathVariable @Positive Long id,
            @Valid @RequestBody AssignTripRequest request) {
        return service.assign(id, request);
    }

    @GetMapping("/api/trips/{id}/shipments")
    @Operation(summary = "List a trip's shipment assignments", description = "Returns transport summaries without customer contact details.")
    public List<ShipmentAssignmentResponse> findByTrip(@PathVariable @Positive Long id) {
        return service.findByTrip(id);
    }
}
