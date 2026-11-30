package com.smartshipment.employee.controller;

import java.net.URI;
import java.util.List;
import com.smartshipment.employee.dto.EmployeeRequest;
import com.smartshipment.employee.dto.EmployeeResponse;
import com.smartshipment.employee.service.EmployeeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/employees")
@Tag(name = "Employees", description = "Active staff records and their active trip assignments.")
public class EmployeeController {
    private final EmployeeService service;
    public EmployeeController(EmployeeService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "List active employees")
    public List<EmployeeResponse> findAll() { return service.findAll(); }

    @GetMapping("/{id}")
    @Operation(summary = "Get an active employee")
    public EmployeeResponse findById(@PathVariable @Positive Long id) { return service.findById(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an employee", description = "Employee number and email must be unique. Contacts are optional; deactivated identifiers stay reserved.")
    public ResponseEntity<EmployeeResponse> create(@Valid @RequestBody EmployeeRequest request) {
        EmployeeResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/employees/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an employee")
    public EmployeeResponse update(@PathVariable @Positive Long id, @Valid @RequestBody EmployeeRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Deactivate an employee", description = "Requires removal from all active trip crews. Tracking actors and historical memberships are preserved.")
    public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
