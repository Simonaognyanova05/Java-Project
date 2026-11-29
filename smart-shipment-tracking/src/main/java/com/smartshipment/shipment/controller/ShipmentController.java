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

@RestController
@RequestMapping("/api/shipments")
public class ShipmentController {
    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @GetMapping
    public ShipmentPageResponse findAll(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String trackingNumber,
            @RequestParam(required = false) ShipmentStatus status) {
        return shipmentService.findAll(page, size, trackingNumber, status);
    }

    @PostMapping
    public ResponseEntity<ShipmentResponse> create(@Valid @RequestBody ShipmentRequest request) {
        ShipmentResponse created = shipmentService.create(request);
        return ResponseEntity.created(URI.create("/api/shipments/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    public ShipmentResponse findById(@PathVariable @Positive Long id) {
        return shipmentService.findById(id);
    }
}
