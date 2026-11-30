package com.smartshipment.logging;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.smartshipment.customer.entity.Customer;
import com.smartshipment.customer.repository.CustomerRepository;
import com.smartshipment.customer.service.CustomerService;
import com.smartshipment.employee.entity.Employee;
import com.smartshipment.employee.repository.EmployeeRepository;
import com.smartshipment.employee.service.EmployeeService;
import com.smartshipment.shipment.dto.AssignTripRequest;
import com.smartshipment.shipment.dto.ShipmentRequest;
import com.smartshipment.shipment.dto.ShipmentResponse;
import com.smartshipment.shipment.dto.ShipmentStatusRequest;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.shipment.service.ShipmentAssignmentService;
import com.smartshipment.shipment.service.ShipmentLifecycleService;
import com.smartshipment.shipment.service.ShipmentLoadingService;
import com.smartshipment.shipment.service.ShipmentService;
import com.smartshipment.tracking.repository.TrackingEventRepository;
import com.smartshipment.trip.entity.Trip;
import com.smartshipment.trip.repository.TripRepository;
import com.smartshipment.trip.service.TripService;
import com.smartshipment.vehicle.dto.VehicleRequest;
import com.smartshipment.vehicle.entity.Vehicle;
import com.smartshipment.vehicle.repository.VehicleRepository;
import com.smartshipment.vehicle.service.VehicleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class BusinessLoggingIntegrationTests {
    private static final String SCHEMA = "logging_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void schema(DynamicPropertyRegistry registry) {
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", () -> "true");
    }

    @Autowired ShipmentService shipmentService;
    @Autowired ShipmentAssignmentService assignments;
    @Autowired ShipmentLifecycleService lifecycle;
    @Autowired ShipmentLoadingService loading;
    @Autowired VehicleService vehicleService;
    @Autowired CustomerRepository customers;
    @Autowired EmployeeRepository employees;
    @Autowired VehicleRepository vehicles;
    @Autowired TripRepository trips;
    @Autowired ShipmentRepository shipments;
    @Autowired TrackingEventRepository events;
    @Autowired PlatformTransactionManager transactionManager;

    private final ListAppender<ILoggingEvent> captured = new ListAppender<>();
    private final Map<Logger, Level> levels = new LinkedHashMap<>();
    private final Map<Logger, Boolean> additivity = new LinkedHashMap<>();

    @BeforeEach
    void captureBusinessLogs() {
        captured.start();
        for (Class<?> type : List.of(ShipmentService.class, ShipmentAssignmentService.class,
                ShipmentLifecycleService.class, ShipmentLoadingService.class, VehicleService.class,
                EmployeeService.class, TripService.class, CustomerService.class)) {
            Logger logger = (Logger) LoggerFactory.getLogger(type);
            levels.put(logger, logger.getLevel());
            additivity.put(logger, logger.isAdditive());
            logger.setLevel(Level.INFO);
            logger.setAdditive(false);
            logger.addAppender(captured);
        }
    }

    @AfterEach
    void restoreLoggers() {
        levels.forEach((logger, level) -> {
            logger.detachAppender(captured);
            logger.setLevel(level);
            logger.setAdditive(additivity.get(logger));
        });
        captured.stop();
    }

    private TransactionTemplate transaction() {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.setTimeout(20);
        return transaction;
    }

    private record Fixture(Long customerId, Long employeeId, Long vehicleId, String plate,
            Long firstTripId, Long secondTripId, String email) { }

    private Fixture fixture() {
        return transaction().execute(status -> {
            String suffix = UUID.randomUUID().toString().substring(0, 12);
            Customer customer = customers.saveAndFlush(new Customer("Private", "Sender", suffix + "@example.com", "+359888123456"));
            Employee employee = employees.saveAndFlush(new Employee("Private", "Employee", "LOG-" + suffix));
            Vehicle vehicle = vehicles.saveAndFlush(new Vehicle("REG-" + suffix, new BigDecimal("100.00")));
            var tripIds = new ArrayList<Long>();
            for (int i = 0; i < 2; i++) {
                Trip trip = new Trip("Sofia", "Vienna", Instant.parse("2030-01-01T08:00:00Z"), Instant.parse("2030-01-02T08:00:00Z"));
                trip.setVehicle(vehicle);
                tripIds.add(trips.saveAndFlush(trip).getId());
            }
            return new Fixture(customer.getId(), employee.getId(), vehicle.getId(), vehicle.getRegistrationNumber(),
                    tripIds.get(0), tripIds.get(1), customer.getEmail());
        });
    }

    private ShipmentResponse create(Fixture fixture) {
        return shipmentService.create(new ShipmentRequest(fixture.customerId(), null, "Private Recipient",
                "Private Delivery Address", BigDecimal.TEN, Instant.now().plus(7, ChronoUnit.DAYS)));
    }

    @Test
    void creationIsLoggedOnlyAfterCommitWithoutContactDataOrTrackingToken() {
        Fixture fixture = fixture();
        ShipmentResponse created = transaction().execute(status -> {
            ShipmentResponse shipment = create(fixture);
            assertThat(captured.list).isEmpty();
            return shipment;
        });
        assertThat(captured.list).hasSize(1);
        var entry = captured.list.getFirst();
        assertThat(entry.getLevel()).isEqualTo(Level.INFO);
        assertThat(entry.getFormattedMessage()).contains("shipmentId=" + created.id())
                .doesNotContain("Private Recipient", "Private Delivery Address", fixture.email(), "+359888123456", created.trackingNumber());
        assertThat(shipments.existsById(created.id())).isTrue();
    }

    @Test
    void rolledBackCreationDoesNotLeaveASuccessLog() {
        Fixture fixture = fixture();
        Long id = transaction().execute(status -> {
            ShipmentResponse created = create(fixture);
            assertThat(captured.list).isEmpty();
            status.setRollbackOnly();
            return created.id();
        });
        assertThat(captured.list).isEmpty();
        assertThat(shipments.existsById(id)).isFalse();
    }

    @Test
    void repeatingTheSameTripDoesNotProduceAnotherChangeLog() {
        Fixture fixture = fixture();
        var shipment = create(fixture);
        var assigned = assignments.assign(shipment.id(), new AssignTripRequest(fixture.firstTripId(), shipment.version()));
        captured.list.clear();
        assignments.assign(shipment.id(), new AssignTripRequest(fixture.firstTripId(), assigned.version()));
        assertThat(captured.list).isEmpty();
        assertThat(shipmentService.findById(shipment.id()).tripId()).isEqualTo(fixture.firstTripId());
    }

    @Test
    void reassignmentsInOneTransactionKeepTheirOriginalTripIds() {
        Fixture fixture = fixture();
        var shipment = create(fixture);
        captured.list.clear();
        transaction().executeWithoutResult(status -> {
            var first = assignments.assign(shipment.id(), new AssignTripRequest(fixture.firstTripId(), shipment.version()));
            assignments.assign(shipment.id(), new AssignTripRequest(fixture.secondTripId(), first.version()));
            assertThat(captured.list).isEmpty();
        });
        assertThat(captured.list).hasSize(2);
        assertThat(captured.list.get(0).getFormattedMessage())
                .contains("fromTripId=null", "toTripId=" + fixture.firstTripId());
        assertThat(captured.list.get(1).getFormattedMessage())
                .contains("fromTripId=" + fixture.firstTripId(), "toTripId=" + fixture.secondTripId());
    }

    @Test
    void rolledBackLoadingIsSilentAndCommittedLoadingHasOneEntry() {
        Fixture fixture = fixture();
        var shipment = create(fixture);
        var assigned = assignments.assign(shipment.id(), new AssignTripRequest(fixture.firstTripId(), shipment.version()));
        var accepted = lifecycle.updateStatus(shipment.id(), new ShipmentStatusRequest(
                ShipmentStatus.ACCEPTED, fixture.employeeId(), assigned.version()));
        captured.list.clear();
        transaction().executeWithoutResult(status -> {
            loading.load(shipment.id(), fixture.employeeId(), accepted.version());
            assertThat(captured.list).isEmpty();
            status.setRollbackOnly();
        });
        assertThat(captured.list).isEmpty();
        assertThat(shipmentService.findById(shipment.id()).status()).isEqualTo(ShipmentStatus.ACCEPTED);
        assertThat(events.findAllByShipmentIdOrderByOccurredAtAscIdAsc(shipment.id())).hasSize(2);
        loading.load(shipment.id(), fixture.employeeId(), accepted.version());
        assertThat(captured.list).hasSize(1);
        assertThat(captured.list.getFirst().getLoggerName()).isEqualTo(ShipmentLoadingService.class.getName());
        assertThat(captured.list.getFirst().getFormattedMessage())
                .contains("shipmentId=" + shipment.id(), "tripId=" + fixture.firstTripId(), "employeeId=" + fixture.employeeId());
    }

    @Test
    void onlyChangedAndCommittedCapacityProducesALog() {
        Fixture fixture = fixture();
        vehicleService.update(fixture.vehicleId(), new VehicleRequest(fixture.plate(), new BigDecimal("100.00"), "Ford", null, null));
        assertThat(captured.list).isEmpty();
        vehicleService.update(fixture.vehicleId(), new VehicleRequest(fixture.plate(), new BigDecimal("80.00"), "Ford", null, null));
        assertThat(captured.list).hasSize(1);
        assertThat(captured.list.getFirst().getFormattedMessage()).contains("vehicleId=" + fixture.vehicleId(), "fromKg=100", "toKg=80");
        captured.list.clear();
        transaction().executeWithoutResult(status -> {
            vehicleService.update(fixture.vehicleId(), new VehicleRequest(fixture.plate(), new BigDecimal("50.00"), null, null, null));
            status.setRollbackOnly();
        });
        assertThat(captured.list).isEmpty();
        assertThat(vehicles.findById(fixture.vehicleId()).orElseThrow().getCapacityKg()).isEqualByComparingTo("80.00");
    }
}
