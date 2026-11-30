package com.smartshipment.shipment.controller;

import java.util.List;

import com.smartshipment.shipment.dto.ShipmentResponse;
import com.smartshipment.shipment.dto.ShipmentStatusRequest;
import com.smartshipment.shipment.service.ShipmentLifecycleService;
import com.smartshipment.tracking.dto.TrackingEventResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/shipments/{id}")
@Tag(name = "Shipments")
public class ShipmentLifecycleController {
	private final ShipmentLifecycleService lifecycleService;

	public ShipmentLifecycleController(ShipmentLifecycleService lifecycleService) {
		this.lifecycleService = lifecycleService;
	}

	@PatchMapping("/status")
	@Operation(summary = "Change shipment status", description = """
			Records the next status and a history event in one transaction.
			Send an active employeeId and the current expectedVersion.
			Skipping, reversing, or repeating statuses returns 409.
			LOADED is handled by the loading service and is not accepted here.
			""")
	public ShipmentResponse updateStatus(@PathVariable @Positive Long id,
			@Valid @RequestBody ShipmentStatusRequest request) {
		return lifecycleService.updateStatus(id, request);
	}

	@GetMapping("/history")
	@Operation(summary = "Read internal shipment history", description = "Ordered by timestamp and event ID; includes the employee who performed each change.")
	public List<TrackingEventResponse> findHistory(@PathVariable @Positive Long id) {
		return lifecycleService.findHistory(id);
	}
}
