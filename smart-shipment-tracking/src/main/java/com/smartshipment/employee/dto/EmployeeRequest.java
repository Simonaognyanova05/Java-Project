package com.smartshipment.employee.dto;

import jakarta.validation.constraints.*;

public record EmployeeRequest(
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotBlank @Size(max = 30) String employeeNumber,
        @Email @Size(max = 254) String email,
        @Size(max = 30) String phone) {
}
