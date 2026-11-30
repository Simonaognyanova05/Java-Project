package com.smartshipment.employee.mapper;

import java.util.Locale;
import com.smartshipment.employee.dto.EmployeeRequest;
import com.smartshipment.employee.dto.EmployeeResponse;
import com.smartshipment.employee.entity.Employee;
import com.smartshipment.trip.entity.Trip;
import org.springframework.stereotype.Component;

@Component
public class EmployeeMapper {
    public Employee toEntity(EmployeeRequest request) {
        Employee employee = new Employee(request.firstName().trim(), request.lastName().trim(),
                request.employeeNumber().trim().toUpperCase(Locale.ROOT));
        updateEntity(employee, request);
        return employee;
    }

    public void updateEntity(Employee employee, EmployeeRequest request) {
        employee.setFirstName(request.firstName().trim());
        employee.setLastName(request.lastName().trim());
        employee.setEmployeeNumber(request.employeeNumber().trim().toUpperCase(Locale.ROOT));
        String email = optional(request.email());
        employee.setEmail(email == null ? null : email.toLowerCase(Locale.ROOT));
        employee.setPhone(optional(request.phone()));
    }

    private String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public EmployeeResponse toResponse(Employee employee) {
        var tripIds = employee.getTrips().stream().filter(trip -> !trip.isDeleted()).map(Trip::getId).sorted().toList();
        return new EmployeeResponse(employee.getId(), employee.getFirstName(), employee.getLastName(),
                employee.getEmployeeNumber(), employee.getEmail(), employee.getPhone(), tripIds);
    }
}
