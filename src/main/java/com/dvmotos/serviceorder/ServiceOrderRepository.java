package com.dvmotos.serviceorder;


import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface ServiceOrderRepository extends JpaRepository<ServiceOrder, Long> {
    Page<ServiceOrder> findByVehicleId(Long vehicleId, Pageable pageable);

    @Query("SELECT COUNT(so) FROM ServiceOrder so WHERE so.status = :status")
    Long countByStatus(@Param("status") ServiceOrderStatus status);

    @Query("SELECT so FROM ServiceOrder so WHERE (:status IS NULL OR so.status = :status) AND (" +
            "LOWER(so.client.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(so.vehicle.licensePlate) LIKE LOWER(CONCAT('%', :plateSearch, '%')) OR " +
            "LOWER(so.vehicle.model) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<ServiceOrder> search(@Param("search") String search, @Param("plateSearch") String plateSearch,
            @Param("status") ServiceOrderStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT so FROM ServiceOrder so WHERE so.id = :id")
    Optional<ServiceOrder> findByIdWithLock(@Param("id") Long id);
}
