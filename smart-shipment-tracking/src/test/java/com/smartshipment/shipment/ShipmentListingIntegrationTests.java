package com.smartshipment.shipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import com.smartshipment.customer.entity.Customer;
import com.smartshipment.customer.repository.CustomerRepository;
import com.smartshipment.employee.entity.Employee;
import com.smartshipment.employee.repository.EmployeeRepository;
import com.smartshipment.shipment.dto.ShipmentRequest;
import com.smartshipment.shipment.dto.ShipmentResponse;
import com.smartshipment.shipment.dto.ShipmentStatusRequest;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.shipment.service.ShipmentLifecycleService;
import com.smartshipment.shipment.service.ShipmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@com.smartshipment.security.AuthenticatedApiTest
@Transactional
class ShipmentListingIntegrationTests {
    private static final String SCHEMA = "listing_" + UUID.randomUUID().toString().replace("-", "");
    @DynamicPropertySource
    static void schema(DynamicPropertyRegistry registry) {
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", () -> "true");
    }
    @Autowired MockMvc mvc;
    @Autowired ShipmentService service;
    @Autowired ShipmentLifecycleService lifecycle;
    @Autowired CustomerRepository customers;
    @Autowired EmployeeRepository employees;
    @Autowired ShipmentRepository shipments;

    private ShipmentResponse create(String recipient) {
        Customer customer = customers.saveAndFlush(new Customer("Test", "Sender", UUID.randomUUID() + "@example.com", null));
        return service.create(new ShipmentRequest(customer.getId(), null, recipient, "Vienna 1", BigDecimal.TEN,
                Instant.now().plus(7, ChronoUnit.DAYS)));
    }

    @Test
    void emptyListHasStablePaginationMetadata() throws Exception {
        mvc.perform(get("/api/shipments")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20)).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void threeCreatedShipmentsAppearNewestFirstWithDetailFields() throws Exception {
        var first = create("First");
        var second = create("Second");
        var third = create("Third");
        mvc.perform(get("/api/shipments")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].id").value(third.id()))
                .andExpect(jsonPath("$.content[1].id").value(second.id()))
                .andExpect(jsonPath("$.content[2].id").value(first.id()))
                .andExpect(jsonPath("$.content[0].trackingNumber").value(third.trackingNumber()))
                .andExpect(jsonPath("$.content[0].recipientName").value("Third"))
                .andExpect(jsonPath("$.content[0].status").value("CREATED"));
    }

    @Test
    void pagesDoNotRepeatRecordsAndOutOfRangePreservesTotalCount() throws Exception {
        var first = create("First"); create("Second"); create("Third");
        mvc.perform(get("/api/shipments").param("size", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get("/api/shipments").param("size", "2").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(first.id())).andExpect(jsonPath("$.page").value(1));
        mvc.perform(get("/api/shipments").param("size", "2").param("page", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void trackingSearchIsCaseInsensitiveAndCombinesWithStatus() throws Exception {
        var created = create("Created");
        var accepted = create("Accepted");
        Employee employee = employees.saveAndFlush(new Employee("Ivan", "Staff", "EMP-" + UUID.randomUUID().toString().substring(0, 8)));
        lifecycle.updateStatus(accepted.id(), new ShipmentStatusRequest(ShipmentStatus.ACCEPTED, employee.getId(), accepted.version()));
        mvc.perform(get("/api/shipments").param("trackingNumber", " " + accepted.trackingNumber().substring(0, 12).toUpperCase() + " ")
                        .param("status", "ACCEPTED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(accepted.id()));
        mvc.perform(get("/api/shipments").param("trackingNumber", created.trackingNumber()).param("status", "ACCEPTED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/shipments").param("status", "CREATED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(created.id()));
    }

    @Test
    void searchTreatsSqlWildcardsAsLiteralText() throws Exception {
        create("Test");
        for (String value : new String[] {"%", "_", "\\"}) {
            mvc.perform(get("/api/shipments").param("trackingNumber", value))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    @Test
    void invalidFiltersAreRejectedWithoutChangingShipments() throws Exception {
        for (String size : new String[] {"0", "101"}) {
            mvc.perform(get("/api/shipments").param("size", size)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/shipments").param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/shipments").param("status", "UNKNOWN")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/shipments").param("trackingNumber", "a".repeat(101))).andExpect(status().isBadRequest());
        assertThat(shipments.count()).isZero();
    }
}
