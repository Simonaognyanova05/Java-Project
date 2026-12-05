package com.smartshipment.e2e;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.smartshipment.customer.dto.CustomerRequest;
import com.smartshipment.customer.entity.Customer;
import com.smartshipment.customer.service.CustomerService;
import com.smartshipment.employee.entity.Employee;
import com.smartshipment.employee.repository.EmployeeRepository;
import com.smartshipment.security.AdminAccountRepository;
import com.smartshipment.security.TestAdminAccount;
import com.smartshipment.shipment.dto.AssignTripRequest;
import com.smartshipment.shipment.dto.ShipmentRequest;
import com.smartshipment.shipment.dto.ShipmentStatusRequest;
import com.smartshipment.shipment.entity.Shipment;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.shipment.service.ShipmentAssignmentService;
import com.smartshipment.shipment.service.ShipmentLifecycleService;
import com.smartshipment.shipment.service.ShipmentLoadingService;
import com.smartshipment.shipment.service.ShipmentService;
import com.smartshipment.tracking.entity.TrackingEvent;
import com.smartshipment.tracking.repository.TrackingEventRepository;
import com.smartshipment.trip.dto.TripRequest;
import com.smartshipment.trip.service.TripService;
import com.smartshipment.vehicle.entity.Vehicle;
import com.smartshipment.vehicle.repository.VehicleRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@TestConfiguration(proxyBeanMethods = false)
@Profile("e2e")
public class E2eFixtures {
    @Bean
    SmartInitializingSingleton seedAdminAccount(AdminAccountRepository accounts) {
        return () -> TestAdminAccount.seed(accounts);
    }

    @RestController
    @Profile("e2e")
    @RequestMapping("/__e2e")
    @Transactional
    public static class FixturesController {
        private final CustomerService customers;
        private final EmployeeRepository employees;
        private final VehicleRepository vehicles;
        private final TripService trips;
        private final ShipmentService shipments;
        private final ShipmentAssignmentService assignments;
        private final ShipmentLifecycleService lifecycle;
        private final ShipmentLoadingService loading;
        private final ShipmentRepository shipmentRepository;
        private final TrackingEventRepository events;
        private final JdbcTemplate jdbc;
        private final Environment environment;

        public FixturesController(CustomerService customers, EmployeeRepository employees,
                VehicleRepository vehicles, TripService trips, ShipmentService shipments,
                ShipmentAssignmentService assignments, ShipmentLifecycleService lifecycle,
                ShipmentLoadingService loading, ShipmentRepository shipmentRepository,
                TrackingEventRepository events, JdbcTemplate jdbc, Environment environment) {
            this.customers = customers; this.employees = employees; this.vehicles = vehicles;
            this.trips = trips; this.shipments = shipments; this.assignments = assignments;
            this.lifecycle = lifecycle; this.loading = loading;
            this.shipmentRepository = shipmentRepository; this.events = events;
            this.jdbc = jdbc; this.environment = environment;
        }

        @GetMapping("/health")
        public Map<String, String> health() throws Exception {
            try (var connection = jdbc.getDataSource().getConnection()) {
                return Map.of("database", connection.getMetaData().getDatabaseProductName(),
                        "schema", environment.getRequiredProperty("spring.jpa.properties.hibernate.default_schema"));
            }
        }

        @PostMapping("/cleanup")
        public Map<String, String> cleanup() {
            String schema = environment.getRequiredProperty("spring.jpa.properties.hibernate.default_schema");
            if (!schema.matches("e2e_[a-f0-9]{32}")) throw new IllegalStateException("Not an E2E schema");
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
            return Map.of("removed", schema);
        }

        @PostMapping("/fixtures")
        public Map<String, Object> fixtures() {
            String suffix = UUID.randomUUID().toString().substring(0, 12);
            var customer = customers.create(new CustomerRequest("Тест", "Клиент", suffix + "@example.com", "+359888123456"));
            var vehicle = vehicles.saveAndFlush(new Vehicle("E2E-" + suffix, new BigDecimal("100.00")));
            var small = vehicles.saveAndFlush(new Vehicle("SMALL-" + suffix, new BigDecimal("5.00")));
            var inactive = new Vehicle("OLD-" + suffix, new BigDecimal("100.00"));
            inactive.setDeleted(true);
            vehicles.saveAndFlush(inactive);
            var employee = employees.saveAndFlush(new Employee("Иван", "Тестов", "EMP-" + suffix));
            var inactiveEmployee = new Employee("Неактивен", "Тестов", "OLD-" + suffix);
            inactiveEmployee.setDeleted(true);
            employees.saveAndFlush(inactiveEmployee);
            var trip = trips.create(new TripRequest("София", "Виена", Instant.now().plus(1, ChronoUnit.DAYS),
                    Instant.now().plus(2, ChronoUnit.DAYS), vehicle.getId(), null));
            trips.addEmployee(trip.id(), employee.getId());
            var shipment = shipments.create(request(customer.id(), "10.00"));
            var loaded = shipments.create(request(customer.id(), "10.00"));
            var assigned = assignments.assign(loaded.id(), new AssignTripRequest(trip.id(), loaded.version()));
            var accepted = lifecycle.updateStatus(loaded.id(), new ShipmentStatusRequest(
                    ShipmentStatus.ACCEPTED, employee.getId(), assigned.version()));
            loading.load(loaded.id(), employee.getId(), accepted.version());
            return Map.of("customer", customer, "vehicleId", vehicle.getId(), "smallVehicleId", small.getId(),
                    "inactiveVehicleId", inactive.getId(), "employeeId", employee.getId(),
                    "inactiveEmployeeId", inactiveEmployee.getId(), "trip", trips.findById(trip.id()),
                    "shipment", shipment, "loadedShipment", shipments.findById(loaded.id()));
        }

        private ShipmentRequest request(Long customerId, String weight) {
            return new ShipmentRequest(customerId, null, "Мария Тестова", "Виена, Тестова 1",
                    new BigDecimal(weight), Instant.now().plus(7, ChronoUnit.DAYS));
        }

        @PostMapping("/overdue")
        public Map<String, Integer> overdue() {
            var customer = customers.create(new CustomerRequest("Закъснял", "Клиент", UUID.randomUUID() + "@example.com", null));
            Customer sender = entityManager.getReference(Customer.class, customer.id());
            for (int i = 0; i < 12; i++) {
                Shipment shipment = new Shipment(sender, BigDecimal.ONE);
                shipment.setExpectedDeliveryAt(Instant.now().minus(1 + i, ChronoUnit.DAYS));
                shipmentRepository.saveAndFlush(shipment);
                events.save(new TrackingEvent(shipment, null, ShipmentStatus.CREATED, shipment.getCreatedAt(), null));
            }
            return Map.of("created", 12);
        }

        @jakarta.persistence.PersistenceContext
        private jakarta.persistence.EntityManager entityManager;

        @PostMapping(value = "/decode-qr", consumes = "image/png")
        public Map<String, String> decodeQr(@RequestBody byte[] png) throws Exception {
            var image = ImageIO.read(new ByteArrayInputStream(png));
            var bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
            return Map.of("text", new MultiFormatReader().decode(bitmap).getText());
        }
    }
}
