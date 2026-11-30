package com.smartshipment.shipment.dto;

import java.util.List;

public record ShipmentPageResponse(List<ShipmentResponse> content, int page, int size,
        long totalElements, int totalPages) {
}
