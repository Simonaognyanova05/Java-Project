package com.smartshipment.api;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.smartshipment.customer.entity.Customer;
import com.smartshipment.customer.repository.CustomerRepository;
import com.smartshipment.employee.dto.EmployeeRequest;
import com.smartshipment.exception.GlobalExceptionHandler;
import com.smartshipment.shipment.dto.ShipmentRequest;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.shipment.service.ShipmentService;
import com.smartshipment.tracking.repository.TrackingEventRepository;
import com.smartshipment.trip.dto.TripRequest;
import com.smartshipment.trip.service.TripService;
import com.smartshipment.vehicle.entity.Vehicle;
import com.smartshipment.vehicle.repository.VehicleRepository;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Profile;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

@SpringBootTest
@AutoConfigureMockMvc
@com.smartshipment.security.AuthenticatedApiTest
@ActiveProfiles("api-contract")
@Import(ApiContractIntegrationTests.FailureController.class)
class ApiContractIntegrationTests {
    private static final String SCHEMA = "api_contract_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void schema(DynamicPropertyRegistry registry) {
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", () -> "true");
    }

    @Autowired MockMvc mvc;
    @Autowired RequestMappingHandlerMapping mappings;
    @Autowired CustomerRepository customers;
    @Autowired VehicleRepository vehicles;
    @Autowired ShipmentRepository shipments;
    @Autowired ShipmentService shipmentService;
    @Autowired TripService tripService;
    @Autowired TrackingEventRepository events;

    @Test
    void requestBodyValidationReturnsFieldErrorsInProblemDetail() throws Exception {
        mvc.perform(post("/api/shipments").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Bad Request")).andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Request validation failed."))
                .andExpect(jsonPath("$.instance").value("/api/shipments"))
                .andExpect(jsonPath("$.errors.customerId").isString())
                .andExpect(jsonPath("$.errors.recipientName").isString())
                .andExpect(jsonPath("$.errors.weightKg").isString());
    }

    @Test
    void updateValidationPreservesNestedFieldNames() throws Exception {
        mvc.perform(put("/api/vehicles/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registrationNumber\":\" \",\"capacityKg\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.registrationNumber").isString())
                .andExpect(jsonPath("$.errors.capacityKg").isString());
    }

    @Test
    void invalidPathAndQueryParametersReturnNamedErrors() throws Exception {
        mvc.perform(get("/api/trips/0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.id").isString());
        mvc.perform(get("/api/shipments").param("size", "0")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").isString());
        mvc.perform(get("/api/shipments").param("status", "UNKNOWN")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").value("Invalid value."));
    }

    @Test
    void malformedAndMissingBodiesHaveControlledMessages() throws Exception {
        for (String body : new String[] {"{", ""}) {
            mvc.perform(post("/api/shipments").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("Request body is missing or contains invalid JSON."));
        }
    }

    @Test
    void missingRecordsKeepTheirStatusAndBusinessReason() throws Exception {
        mvc.perform(get("/api/shipments/999999999"))
                .andExpect(status().isNotFound()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404)).andExpect(jsonPath("$.detail").value("Shipment not found"))
                .andExpect(jsonPath("$.instance").value("/api/shipments/999999999"));
    }

    @Test
    void businessConflictKeepsItsReasonAndRollsBackAssignment() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        Customer customer = customers.saveAndFlush(new Customer("Test", "Sender", suffix + "@example.com", null));
        Vehicle vehicle = vehicles.saveAndFlush(new Vehicle("API-" + suffix, new BigDecimal("5.00")));
        var trip = tripService.create(new TripRequest("Sofia", "Vienna", Instant.parse("2030-01-01T08:00:00Z"),
                Instant.parse("2030-01-02T08:00:00Z"), vehicle.getId(), null));
        var shipment = shipmentService.create(new ShipmentRequest(customer.getId(), null, "Maria", "Vienna 1",
                BigDecimal.TEN, Instant.parse("2030-01-03T08:00:00Z")));
        mvc.perform(put("/api/shipments/" + shipment.id() + "/trip").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":" + trip.id() + ",\"expectedVersion\":0}"))
                .andExpect(status().isConflict()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409)).andExpect(jsonPath("$.detail").value("Trip capacity would be exceeded"));
        assertThat(shipmentService.findById(shipment.id()).tripId()).isNull();
        assertThat(shipments.findById(shipment.id()).orElseThrow().getVersion()).isZero();
        assertThat(events.findAllByShipmentIdOrderByOccurredAtAscIdAsc(shipment.id())).hasSize(1);
    }

    @Test
    void databaseAndLockFailuresUseConflictResponsesWithoutInternalDetails() throws Exception {
        for (String kind : new String[] {"integrity", "optimistic", "lock"}) {
            String body = mvc.perform(get("/__contract/failure/" + kind))
                    .andExpect(status().isConflict()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(409)).andExpect(jsonPath("$.detail").isString())
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain("private");
        }
    }

    @Test
    void serviceConstraintViolationsReturnFieldErrors() throws Exception {
        mvc.perform(get("/__contract/constraint")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").isString())
                .andExpect(jsonPath("$.errors.employeeNumber").isString());
    }

    @Test
    void unexpectedAndExplicitServerErrorsDoNotExposeExceptionMessages() throws Exception {
        for (String kind : new String[] {"unexpected", "server-status"}) {
            String body = mvc.perform(get("/__contract/failure/" + kind)).andExpect(status().isInternalServerError())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain("private").doesNotContain("stackTrace");
        }
    }

    @Test
    void logsOnlyServerErrorsAndLockFailuresOnceUsingTheRoutePattern() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        Level previousLevel = logger.getLevel();
        boolean previousAdditivity = logger.isAdditive();
        var captured = new ListAppender<ILoggingEvent>();
        captured.start();
        logger.setLevel(Level.INFO);
        logger.setAdditive(false);
        logger.addAppender(captured);
        try {
            mvc.perform(get("/__contract/failure/sensitive-token").queryParam("email", "sensitive@example.com"))
                    .andExpect(status().isInternalServerError());
            mvc.perform(get("/__contract/failure/server-status")).andExpect(status().isInternalServerError());
            mvc.perform(get("/__contract/failure/lock")).andExpect(status().isConflict());
            mvc.perform(get("/__contract/failure/integrity")).andExpect(status().isConflict());
            mvc.perform(get("/__contract/failure/optimistic")).andExpect(status().isConflict());
            mvc.perform(post("/api/shipments").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(get("/api/tracking/sensitive-tracking-token")).andExpect(status().isNotFound());
            assertThat(captured.list).hasSize(3);
            assertThat(captured.list).extracting(ILoggingEvent::getLevel).containsExactly(Level.ERROR, Level.ERROR, Level.WARN);
            for (var entry : captured.list) {
                assertThat(entry.getFormattedMessage()).contains("GET /__contract/failure/{kind}")
                        .doesNotContain("sensitive-token", "sensitive@example.com", "sensitive-tracking-token");
            }
            assertThat(captured.list.get(0).getThrowableProxy()).isNotNull();
            assertThat(captured.list.get(2).getThrowableProxy()).isNull();
        } finally {
            logger.detachAppender(captured);
            logger.setLevel(previousLevel);
            logger.setAdditive(previousAdditivity);
            captured.stop();
        }
    }

    @Test
    void frameworkErrorsPreserveStatusAndAllowHeader() throws Exception {
        mvc.perform(delete("/api/shipments/1")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")))
                .andExpect(jsonPath("$.status").value(405));
        mvc.perform(get("/missing-contract-path")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.instance").value("/missing-contract-path"));
        mvc.perform(get("/api/shipments/999999999/qr-code")).andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void openApiDocumentsEveryProductionOperationAndErrorContract() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Smart Shipment Tracking API"))
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.errors.additionalProperties.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.AssignTripRequest.properties.expectedVersion.description", containsString("version")))
                .andExpect(jsonPath("$.components.schemas.ShipmentRequest.properties.trackingNumber").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.TripRequest.properties.scheduleValid").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/shipments'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/shipments'].post.responses['200']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/shipments/{id}/qr-code'].get.responses['200'].content['image/png'].schema.format").value("binary"))
                .andReturn().getResponse().getContentAsString();
        var paths = JsonMapper.builder().build().readTree(body).get("paths");
        for (var mapping : mappings.getHandlerMethods().keySet()) {
            for (String path : mapping.getPatternValues()) {
                if (!path.startsWith("/api/")) continue;
                for (var method : mapping.getMethodsCondition().getMethods()) {
                    var operation = paths.get(path).get(method.name().toLowerCase());
                    assertThat(operation).as(method + " " + path).isNotNull();
                    assertThat(operation.get("summary").asString()).isNotBlank();
                    assertThat(operation.get("responses").has("400")).isTrue();
                    assertThat(operation.get("responses").has("500")).isTrue();
                }
            }
        }
        assertThat(paths.has("/__contract/failure/{kind}")).isFalse();
    }

    @Test
    void swaggerUiAndItsConfigurationAreServed() throws Exception {
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.url", endsWith("/v3/api-docs")));
    }

    @RestController
    @Profile("api-contract")
    @RequestMapping("/__contract")
    public static class FailureController {
        private final Validator validator;
        public FailureController(Validator validator) { this.validator = validator; }

        @GetMapping("/constraint")
        public void constraint() {
            throw new ConstraintViolationException(validator.validate(new EmployeeRequest(null, null, null, null, null)));
        }

        @GetMapping("/failure/{kind}")
        public void failure(@PathVariable String kind) {
            switch (kind) {
                case "integrity" -> throw new DataIntegrityViolationException("private constraint details");
                case "optimistic" -> throw new ObjectOptimisticLockingFailureException("private entity", 1L);
                case "lock" -> throw new CannotAcquireLockException("private lock details");
                case "server-status" -> throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "private server details");
                default -> throw new IllegalStateException("private exception details");
            }
        }
    }
}
