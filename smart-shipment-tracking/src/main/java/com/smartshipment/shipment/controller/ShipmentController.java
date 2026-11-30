package com.smartshipment.shipment.controller;

import java.net.URI;
import com.smartshipment.shipment.dto.ShipmentRequest;
import com.smartshipment.shipment.dto.ShipmentResponse;
import com.smartshipment.shipment.dto.ShipmentPageResponse;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.service.ShipmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/shipments")
@Tag(name = "Shipments", description = "Shipment creation, listing, lifecycle, history, and reports.")
public class ShipmentController {
    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @GetMapping
    @Operation(summary = "List shipments", description = "Newest first. Pages are zero-based, with 1–100 records. Tracking and status filters combine with AND.")
    public ShipmentPageResponse findAll(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Case-insensitive literal part of a tracking number.")
            @RequestParam(required = false) @Size(max = 100) String trackingNumber,
            @RequestParam(required = false) ShipmentStatus status) {
        return shipmentService.findAll(page, size, trackingNumber, status);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a shipment", description = "Creates the tracking number and initial CREATED event together. The delivery deadline must be in the future.")
    @ApiResponse(responseCode = "404", ref = "#/components/responses/NotFound")
    public ResponseEntity<ShipmentResponse> create(@Valid @RequestBody ShipmentRequest request) {
        ShipmentResponse created = shipmentService.create(request);
        return ResponseEntity.created(URI.create("/api/shipments/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get shipment details")
    public ShipmentResponse findById(@PathVariable @Positive Long id) {
        return shipmentService.findById(id);
    }
}
