package com.smartshipment.employee.repository;

import java.util.Optional;
import java.util.List;
import com.smartshipment.employee.entity.Employee;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    @EntityGraph(attributePaths = "trips")
    Optional<Employee> findByIdAndDeletedFalse(Long id);

    @EntityGraph(attributePaths = "trips")
    List<Employee> findAllByDeletedFalseOrderByIdAsc();
    boolean existsByEmployeeNumberIgnoreCaseAndIdNot(String employeeNumber, Long id);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Employee e where e.id = :id and e.deleted = false")
    Optional<Employee> findActiveForUpdate(@Param("id") Long id);
}
