package com.smartshipment.shipment.controller;

import com.smartshipment.shipment.service.ShipmentQrCodeService;

import jakarta.validation.constraints.Positive;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/shipments")
@Tag(name = "Shipments")
public class ShipmentQrCodeController {
	private final ShipmentQrCodeService qrCodeService;

	public ShipmentQrCodeController(ShipmentQrCodeService qrCodeService) {
		this.qrCodeService = qrCodeService;
	}

	@GetMapping(value = "/{id}/qr-code", produces = MediaType.IMAGE_PNG_VALUE)
	@Operation(summary = "Generate a shipment QR image", description = "The PNG encodes the public tracking URL. It is generated on demand, not stored in the database.")
	@ApiResponse(responseCode = "200", description = "PNG QR image", content = @Content(
			mediaType = MediaType.IMAGE_PNG_VALUE, schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> getQrCode(@PathVariable @Positive Long id) {
		return ResponseEntity.ok()
				.contentType(MediaType.IMAGE_PNG)
				.cacheControl(CacheControl.noCache())
				.body(qrCodeService.generateForShipment(id));
	}
}
