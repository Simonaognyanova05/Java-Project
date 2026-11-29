package com.smartshipment.vehicle.repository;

import java.util.Optional;
import java.util.List;
import com.smartshipment.vehicle.entity.Vehicle;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    Optional<Vehicle> findByIdAndDeletedFalse(Long id);
    List<Vehicle> findAllByDeletedFalseOrderByIdAsc();
    boolean existsByRegistrationNumberIgnoreCaseAndIdNot(String registrationNumber, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id and v.deleted = false")
    Optional<Vehicle> findActiveForUpdate(@Param("id") Long id);
}
