package com.smartshipment.management;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.smartshipment.customer.entity.Customer;
import com.smartshipment.customer.repository.CustomerRepository;
import com.smartshipment.employee.dto.EmployeeRequest;
import com.smartshipment.employee.entity.Employee;
import com.smartshipment.employee.repository.EmployeeRepository;
import com.smartshipment.employee.service.EmployeeService;
import com.smartshipment.shipment.dto.AssignTripRequest;
import com.smartshipment.shipment.entity.Shipment;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.shipment.service.ShipmentAssignmentService;
import com.smartshipment.trip.entity.Trip;
import com.smartshipment.trip.repository.TripRepository;
import com.smartshipment.trip.service.TripService;
import com.smartshipment.vehicle.dto.VehicleRequest;
import com.smartshipment.vehicle.entity.Vehicle;
import com.smartshipment.vehicle.repository.VehicleRepository;
import com.smartshipment.vehicle.service.VehicleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class FleetStaffConcurrencyIntegrationTests {
    private static final String SCHEMA = "fleet_staff_" + UUID.randomUUID().toString().replace("-", "");
    @DynamicPropertySource
    static void schema(DynamicPropertyRegistry registry) {
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", () -> "true");
    }
    @Autowired VehicleService vehicleService;
    @Autowired EmployeeService employeeService;
    @Autowired ShipmentAssignmentService assignments;
    @Autowired TripService tripService;
    @Autowired VehicleRepository vehicles;
    @Autowired EmployeeRepository employees;
    @Autowired TripRepository trips;
    @Autowired CustomerRepository customers;
    @Autowired ShipmentRepository shipments;
    @Autowired PlatformTransactionManager transactionManager;

    private TransactionTemplate transaction() {
        var tx = new TransactionTemplate(transactionManager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.setTimeout(20);
        return tx;
    }
    private record Fixture(long vehicleId, String plate, long tripId, long shipmentId, long employeeId) { }
    private Fixture fixture() {
        return transaction().execute(status -> {
            String code = UUID.randomUUID().toString().substring(0, 12);
            Vehicle vehicle = vehicles.saveAndFlush(new Vehicle("REG-" + code, new BigDecimal("100.00")));
            Trip trip = new Trip("Sofia", "Vienna", Instant.parse("2030-01-01T08:00:00Z"), Instant.parse("2030-01-02T08:00:00Z"));
            trip.setVehicle(vehicle); trips.saveAndFlush(trip);
            Customer customer = customers.saveAndFlush(new Customer("Test", "Customer", code + "@example.com", null));
            Shipment shipment = shipments.saveAndFlush(new Shipment(customer, new BigDecimal("60.00")));
            Employee employee = employees.saveAndFlush(new Employee("Ivan", "Test", "EMP-" + code));
            return new Fixture(vehicle.getId(), vehicle.getRegistrationNumber(), trip.getId(), shipment.getId(), employee.getId());
        });
    }
    private boolean compete(Runnable action, CyclicBarrier barrier) {
        try {
            transaction().executeWithoutResult(status -> {
                try { barrier.await(10, TimeUnit.SECONDS); }
                catch (Exception e) { throw new IllegalStateException(e); }
                action.run();
            });
            return true;
        } catch (ResponseStatusException e) {
            assertThat(e.getStatusCode().value()).isIn(404, 409);
            return false;
        }
    }
    private void race(Runnable first, Runnable second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> compete(first, barrier));
            var b = executor.submit(() -> compete(second, barrier));
            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void capacityReductionAndAssignmentCannotCommitAnOverloadedTrip() throws Exception {
        Fixture f = fixture();
        race(() -> vehicleService.update(f.vehicleId(), new VehicleRequest(f.plate(), new BigDecimal("50.00"), null, null, null)),
                () -> assignments.assign(f.shipmentId(), new AssignTripRequest(f.tripId(), 0L)));
        transaction().executeWithoutResult(status -> assertThat(shipments.totalAssignedWeight(f.tripId()))
                .isLessThanOrEqualTo(vehicles.findById(f.vehicleId()).orElseThrow().getCapacityKg()));
    }

    @Test
    void deactivationAndAssignmentCannotCommitAnInactiveAssignedVehicle() throws Exception {
        Fixture f = fixture();
        race(() -> vehicleService.delete(f.vehicleId()),
                () -> assignments.assign(f.shipmentId(), new AssignTripRequest(f.tripId(), 0L)));
        transaction().executeWithoutResult(status -> {
            boolean inactive = vehicles.findById(f.vehicleId()).orElseThrow().isDeleted();
            boolean assigned = shipments.findById(f.shipmentId()).orElseThrow().getTrip() != null;
            assertThat(inactive && assigned).isFalse();
        });
    }

    @Test
    void employeeDeactivationAndCrewAssignmentCannotBothSucceed() throws Exception {
        Fixture f = fixture();
        race(() -> employeeService.delete(f.employeeId()), () -> tripService.addEmployee(f.tripId(), f.employeeId()));
        transaction().executeWithoutResult(status -> {
            Employee employee = employees.findById(f.employeeId()).orElseThrow();
            assertThat(employee.isDeleted() && trips.existsByEmployeesIdAndDeletedFalse(employee.getId())).isFalse();
        });
    }

    @Test
    void concurrentEmployeeNumbersAreProtectedByTheDatabaseConstraint() throws Exception {
        String number = "RACE-" + UUID.randomUUID().toString().substring(0, 12);
        race(() -> employeeService.create(new EmployeeRequest("Ivan", "A", number.toLowerCase(), null, null)),
                () -> employeeService.create(new EmployeeRequest("Maria", "B", number.toUpperCase(), null, null)));
    }
}
