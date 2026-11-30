package com.smartshipment.shipment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;

import com.smartshipment.customer.entity.Customer;
import com.smartshipment.customer.repository.CustomerRepository;
import com.smartshipment.logging.TransactionLog;
import com.smartshipment.shipment.dto.ShipmentRequest;
import com.smartshipment.shipment.dto.ShipmentResponse;
import com.smartshipment.shipment.dto.ShipmentPageResponse;
import com.smartshipment.shipment.entity.Shipment;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.mapper.ShipmentMapper;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.tracking.entity.TrackingEvent;
import com.smartshipment.tracking.repository.TrackingEventRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
@Validated
@Transactional(isolation = Isolation.READ_COMMITTED)
public class ShipmentService {
    private static final Logger log = LoggerFactory.getLogger(ShipmentService.class);

    private final ShipmentRepository shipments;
    private final CustomerRepository customers;
    private final ShipmentMapper mapper;
    private final TrackingEventRepository events;
    private final Clock clock;

    public ShipmentService(ShipmentRepository shipments, CustomerRepository customers, ShipmentMapper mapper,
            TrackingEventRepository events, Clock clock) {
        this.shipments = shipments;
        this.customers = customers;
        this.mapper = mapper;
        this.events = events;
        this.clock = clock;
    }

    public ShipmentResponse create(@Valid ShipmentRequest request) {
        Customer customer = customers.findById(request.customerId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
        Instant createdAt = Instant.now(clock);
        Shipment shipment = shipments.saveAndFlush(mapper.toEntity(request, customer, createdAt));
        events.saveAndFlush(new TrackingEvent(shipment, null, ShipmentStatus.CREATED, createdAt, null));
        Long shipmentId = shipment.getId();
        TransactionLog.afterCommit(() -> log.info("Shipment created: shipmentId={}", shipmentId));
        return mapper.toResponse(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentPageResponse findAll(@Min(0) int page, @Min(1) @Max(100) int size,
            @Size(max = 100) String trackingNumber, ShipmentStatus status) {
        String search = trackingNumber == null ? "" : trackingNumber.trim().toLowerCase(Locale.ROOT);
        Specification<Shipment> filters = (root, query, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (!search.isEmpty()) {
                String literal = search.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                predicates.add(builder.like(builder.lower(root.get("trackingNumber")), "%" + literal + "%", '\\'));
            }
            if (status != null) predicates.add(builder.equal(root.get("status"), status));
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        var result = shipments.findAll(filters, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new ShipmentPageResponse(result.getContent().stream().map(mapper::toResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ShipmentResponse findById(@NotNull @Positive Long id) {
        return mapper.toResponse(shipments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment not found")));
    }
}
