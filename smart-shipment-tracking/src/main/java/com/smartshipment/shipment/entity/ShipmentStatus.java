package com.smartshipment.shipment.entity;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(enumAsRef = true, description = "Ordered lifecycle: CREATED -> ACCEPTED -> LOADED -> IN_TRANSIT -> DELIVERED.")
public enum ShipmentStatus {
    CREATED, ACCEPTED, LOADED, IN_TRANSIT, DELIVERED
}
