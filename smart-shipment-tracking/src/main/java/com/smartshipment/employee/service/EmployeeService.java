package com.smartshipment.employee.service;

import java.util.List;
import com.smartshipment.logging.TransactionLog;
import com.smartshipment.employee.dto.EmployeeRequest;
import com.smartshipment.employee.dto.EmployeeResponse;
import com.smartshipment.employee.entity.Employee;
import com.smartshipment.employee.mapper.EmployeeMapper;
import com.smartshipment.employee.repository.EmployeeRepository;
import com.smartshipment.trip.repository.TripRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
@Validated
@Transactional(isolation = Isolation.READ_COMMITTED)
public class EmployeeService {
    private static final Logger log = LoggerFactory.getLogger(EmployeeService.class);

    private final EmployeeRepository employees;
    private final TripRepository trips;
    private final EmployeeMapper mapper;

    public EmployeeService(EmployeeRepository employees, TripRepository trips, EmployeeMapper mapper) {
        this.employees = employees;
        this.trips = trips;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<EmployeeResponse> findAll() {
        return employees.findAllByDeletedFalseOrderByIdAsc().stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public EmployeeResponse findById(@NotNull @Positive Long id) {
        return mapper.toResponse(employees.findByIdAndDeletedFalse(id).orElseThrow(this::notFound));
    }

    public EmployeeResponse create(@NotNull @Valid EmployeeRequest request) {
        checkUnique(request, 0L);
        return save(mapper.toEntity(request));
    }

    public EmployeeResponse update(@NotNull @Positive Long id, @NotNull @Valid EmployeeRequest request) {
        Employee employee = employees.findActiveForUpdate(id).orElseThrow(this::notFound);
        checkUnique(request, id);
        mapper.updateEntity(employee, request);
        return save(employee);
    }

    public void delete(@NotNull @Positive Long id) {
        Employee employee = employees.findActiveForUpdate(id).orElseThrow(this::notFound);
        if (trips.existsByEmployeesIdAndDeletedFalse(id)) {
            throw conflict("Remove the employee from active trip crews before deactivation");
        }
        employee.setDeleted(true);
        TransactionLog.afterCommit(() -> log.info("Employee deactivated: employeeId={}", id));
    }

    private void checkUnique(EmployeeRequest request, Long id) {
        if (employees.existsByEmployeeNumberIgnoreCaseAndIdNot(request.employeeNumber().trim(), id)
                || (request.email() != null && !request.email().isBlank()
                    && employees.existsByEmailIgnoreCaseAndIdNot(request.email().trim(), id))) {
            throw conflict("Employee number or email already exists");
        }
    }

    private EmployeeResponse save(Employee employee) {
        try {
            return mapper.toResponse(employees.saveAndFlush(employee));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Employee number or email already exists", exception);
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Active employee not found");
    }

    private ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }
}
