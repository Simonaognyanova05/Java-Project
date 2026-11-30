package com.smartshipment.employee.dto;

import java.util.List;

public record EmployeeResponse(Long id, String firstName, String lastName, String employeeNumber,
        String email, String phone, List<Long> tripIds) {
}
