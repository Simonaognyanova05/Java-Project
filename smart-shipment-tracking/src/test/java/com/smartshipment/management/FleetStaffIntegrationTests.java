package com.smartshipment.management;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import com.smartshipment.customer.entity.Customer;
import com.smartshipment.customer.repository.CustomerRepository;
import com.smartshipment.employee.dto.EmployeeRequest;
import com.smartshipment.employee.entity.Employee;
import com.smartshipment.employee.repository.EmployeeRepository;
import com.smartshipment.employee.service.EmployeeService;
import com.smartshipment.shipment.dto.AssignTripRequest;
import com.smartshipment.shipment.dto.ShipmentRequest;
import com.smartshipment.shipment.dto.ShipmentStatusRequest;
import com.smartshipment.shipment.entity.Shipment;
import com.smartshipment.shipment.entity.ShipmentStatus;
import com.smartshipment.shipment.repository.ShipmentRepository;
import com.smartshipment.shipment.service.ShipmentAssignmentService;
import com.smartshipment.shipment.service.ShipmentLifecycleService;
import com.smartshipment.shipment.service.ShipmentService;
import com.smartshipment.trip.entity.Trip;
import com.smartshipment.trip.repository.TripRepository;
import com.smartshipment.trip.service.TripService;
import com.smartshipment.vehicle.dto.VehicleRequest;
import com.smartshipment.vehicle.entity.Vehicle;
import com.smartshipment.vehicle.repository.VehicleRepository;
import com.smartshipment.vehicle.service.VehicleService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
@com.smartshipment.security.AuthenticatedApiTest
@Transactional
class FleetStaffIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired VehicleRepository vehicles;
    @Autowired EmployeeRepository employees;
    @Autowired TripRepository trips;
    @Autowired CustomerRepository customers;
    @Autowired ShipmentRepository shipments;
    @Autowired VehicleService vehicleService;
    @Autowired EmployeeService employeeService;
    @Autowired TripService tripService;
    @Autowired ShipmentAssignmentService assignments;
    @Autowired ShipmentService shipmentService;
    @Autowired ShipmentLifecycleService lifecycle;
    @Autowired EntityManager entityManager;

    private String suffix() { return UUID.randomUUID().toString().substring(0, 12); }
    private String vehicleBody(String plate, String capacity) {
        return """
                {"registrationNumber":"%s","capacityKg":%s,"make":" Ford ","model":"Transit","vehicleType":"VAN"}
                """.formatted(plate, capacity);
    }
    private String employeeBody(String number, String email) {
        return """
                {"firstName":" Иван ","lastName":"Тестов","employeeNumber":"%s","email":%s,"phone":" "}
                """.formatted(number, email == null ? "null" : '"' + email + '"');
    }
    private Vehicle vehicle() { return vehicles.saveAndFlush(new Vehicle("REG-" + suffix(), new BigDecimal("100.00"))); }
    private Trip trip(Vehicle vehicle) {
        Trip trip = new Trip("Sofia", "Vienna", Instant.parse("2030-01-01T08:00:00Z"), Instant.parse("2030-01-02T08:00:00Z"));
        trip.setVehicle(vehicle);
        return trips.saveAndFlush(trip);
    }
    private Customer customer() { return customers.saveAndFlush(new Customer("Test", "Customer", suffix() + "@example.com", null)); }
    private Shipment reserve(Trip trip, String weight) {
        Shipment shipment = shipments.saveAndFlush(new Shipment(customer(), new BigDecimal(weight)));
        assignments.assign(shipment.getId(), new AssignTripRequest(trip.getId(), 0L));
        return shipment;
    }
    private VehicleRequest update(Vehicle vehicle, String capacity) {
        return new VehicleRequest(vehicle.getRegistrationNumber(), new BigDecimal(capacity), "Ford", "Transit", "VAN");
    }

    @Test
    void vehicleCrudNormalizesIdentifiersAndSoftDeletes() throws Exception {
        String number = "reg-" + suffix();
        String location = mvc.perform(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleBody(number, "100.00")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.registrationNumber").value(number.toUpperCase()))
                .andExpect(jsonPath("$.make").value("Ford")).andReturn().getResponse().getHeader("Location");
        Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
        mvc.perform(get(location)).andExpect(status().isOk());
        mvc.perform(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleBody(number.toUpperCase(), "100")))
                .andExpect(status().isConflict());
        mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON).content(vehicleBody(number, "120.50")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.capacityKg").value(120.5));
        mvc.perform(delete(location)).andExpect(status().isNoContent());
        mvc.perform(get(location)).andExpect(status().isNotFound());
        mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON).content(vehicleBody(number, "100"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/vehicles")).andExpect(jsonPath("$[?(@.id == " + id + ")]").isEmpty());
        assertThat(vehicles.findById(id).orElseThrow().isDeleted()).isTrue();
        mvc.perform(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleBody(number, "100"))).andExpect(status().isConflict());
    }

    @Test
    void employeeCrudEnforcesNumberAndEmailUniquenessAndSoftDeletes() throws Exception {
        String number = "emp-" + suffix();
        String email = suffix() + "@EXAMPLE.COM";
        String location = mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(employeeBody(number, email)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.firstName").value("Иван"))
                .andExpect(jsonPath("$.email").value(email.toLowerCase())).andExpect(jsonPath("$.phone").isEmpty())
                .andReturn().getResponse().getHeader("Location");
        Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
        mvc.perform(get(location)).andExpect(status().isOk()).andExpect(jsonPath("$.tripIds").isEmpty());
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(employeeBody(number.toUpperCase(), null)))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(employeeBody("OTHER-" + suffix(), email.toLowerCase())))
                .andExpect(status().isConflict());
        mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON).content(employeeBody(number, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").isEmpty());
        mvc.perform(delete(location)).andExpect(status().isNoContent());
        mvc.perform(get(location)).andExpect(status().isNotFound());
        mvc.perform(get("/api/employees")).andExpect(jsonPath("$[?(@.id == " + id + ")]").isEmpty());
        assertThat(employees.findById(id).orElseThrow().isDeleted()).isTrue();
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(employeeBody(number, null))).andExpect(status().isConflict());
    }

    @Test
    void multipleEmployeesCanOmitEmail() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(employeeBody("EMP-" + suffix(), "")))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.email").isEmpty());
        }
    }

    @Test
    void invalidRequestsAndIdentifiersAreRejectedWithoutPersistence() throws Exception {
        long vehicleCount = vehicles.count(), employeeCount = employees.count();
        for (String capacity : new String[] {"0", "-1", "1.001", "null"}) {
            mvc.perform(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleBody("INVALID", capacity))).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/vehicles").contentType(MediaType.APPLICATION_JSON).content(vehicleBody(" ", "100"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(employeeBody(" ", null))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(employeeBody("VALID", "not-an-email"))).andExpect(status().isBadRequest());
        for (String route : new String[] {"/api/vehicles", "/api/employees"}) {
            mvc.perform(get(route + "/0")).andExpect(status().isBadRequest());
            mvc.perform(get(route + "/999999999")).andExpect(status().isNotFound());
        }
        assertThat(vehicles.count()).isEqualTo(vehicleCount);
        assertThat(employees.count()).isEqualTo(employeeCount);
    }

    @Test
    void vehicleCapacityCannotInvalidateReservedWeight() throws Exception {
        Vehicle vehicle = vehicle();
        Trip trip = trip(vehicle);
        reserve(trip, "60.00");
        mvc.perform(put("/api/vehicles/" + vehicle.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(vehicleBody(vehicle.getRegistrationNumber(), "59.99"))).andExpect(status().isConflict());
        entityManager.clear();
        assertThat(vehicles.findById(vehicle.getId()).orElseThrow().getCapacityKg()).isEqualByComparingTo("100");
        vehicleService.update(vehicle.getId(), update(vehicle, "60.00"));
        assertThat(vehicles.findById(vehicle.getId()).orElseThrow().getCapacityKg()).isEqualByComparingTo("60");
    }

    @Test
    void capacityIsCheckedPerActiveTripRatherThanSummingDifferentTrips() {
        Vehicle vehicle = vehicle();
        reserve(trip(vehicle), "30");
        reserve(trip(vehicle), "30");
        vehicleService.update(vehicle.getId(), update(vehicle, "35"));
        assertThat(vehicles.findById(vehicle.getId()).orElseThrow().getCapacityKg()).isEqualByComparingTo("35");
    }

    @Test
    void vehicleDeactivationPreservesHistoricalLinksAndBlocksNewUse() throws Exception {
        Vehicle vehicle = vehicle();
        Trip trip = trip(vehicle);
        Shipment shipment = reserve(trip, "20");
        mvc.perform(delete("/api/vehicles/" + vehicle.getId())).andExpect(status().isConflict());
        assertThat(vehicles.findById(vehicle.getId()).orElseThrow().isDeleted()).isFalse();
        entityManager.createQuery("update Shipment s set s.status = :status where s.id = :id")
                .setParameter("status", ShipmentStatus.DELIVERED).setParameter("id", shipment.getId()).executeUpdate();
        entityManager.clear();
        mvc.perform(delete("/api/vehicles/" + vehicle.getId())).andExpect(status().isNoContent());
        assertThat(trips.findById(trip.getId()).orElseThrow().getVehicle().getId()).isEqualTo(vehicle.getId());
        Shipment incoming = shipments.saveAndFlush(new Shipment(customer(), BigDecimal.ONE));
        assertThatThrownBy(() -> assignments.assign(incoming.getId(), new AssignTripRequest(trip.getId(), 0L)))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void employeeMustLeaveActiveCrewsAndHistorySurvivesDeactivation() throws Exception {
        Employee employee = employees.saveAndFlush(new Employee("Ivan", "Test", "EMP-" + suffix()));
        Trip trip = trip(vehicle());
        tripService.addEmployee(trip.getId(), employee.getId());
        var shipment = shipmentService.create(new ShipmentRequest(customer().getId(), null, "Maria", "Vienna 1", BigDecimal.TEN, Instant.parse("2030-01-03T10:00:00Z")));
        lifecycle.updateStatus(shipment.id(), new ShipmentStatusRequest(ShipmentStatus.ACCEPTED, employee.getId(), shipment.version()));
        mvc.perform(get("/api/employees/" + employee.getId())).andExpect(jsonPath("$.tripIds[0]").value(trip.getId()));
        mvc.perform(delete("/api/employees/" + employee.getId())).andExpect(status().isConflict());
        tripService.removeEmployee(trip.getId(), employee.getId());
        mvc.perform(delete("/api/employees/" + employee.getId())).andExpect(status().isNoContent());
        mvc.perform(get("/api/shipments/" + shipment.id() + "/history")).andExpect(status().isOk())
                .andExpect(jsonPath("$[1].employeeId").value(employee.getId()));
        mvc.perform(put("/api/trips/" + trip.getId() + "/employees/" + employee.getId())).andExpect(status().isNotFound());
    }

    @Test
    void employeeCanBeDeactivatedAfterTripDeactivationWithoutDeletingHistoricalMembership() throws Exception {
        Employee employee = employees.saveAndFlush(new Employee("Ivan", "OldTrip", "EMP-" + suffix()));
        Trip trip = trip(vehicle());
        tripService.addEmployee(trip.getId(), employee.getId());
        tripService.delete(trip.getId());
        employeeService.delete(employee.getId());
        entityManager.flush(); entityManager.clear();
        assertThat(employees.findById(employee.getId()).orElseThrow().getTrips()).extracting(Trip::getId).contains(trip.getId());
    }
}
