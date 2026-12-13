package com.dvmotos.repository;

import com.dvmotos.entity.ServiceOrder;
import com.dvmotos.entity.ServiceOrderStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ServiceOrderRepository extends JpaRepository<ServiceOrder, Long> {
    Page<ServiceOrder> findByClientId(Long clientId, Pageable pageable);

    Page<ServiceOrder> findByVehicleId(Long vehicleId, Pageable pageable);

    Page<ServiceOrder> findByStatus(ServiceOrderStatus status, Pageable pageable);

    List<ServiceOrder> findByStatusIn(List<ServiceOrderStatus> statuses);

    @Query("SELECT so FROM ServiceOrder so WHERE so.createdAt BETWEEN :start AND :end")
    List<ServiceOrder> findByPeriod(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("SELECT COUNT(so) FROM ServiceOrder so WHERE so.status = :status")
    Long countByStatus(@Param("status") ServiceOrderStatus status);

    @Query("SELECT so FROM ServiceOrder so WHERE " +
            "LOWER(so.client.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(so.vehicle.licensePlate) LIKE LOWER(CONCAT('%', :plateSearch, '%')) OR " +
            "LOWER(so.vehicle.model) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<ServiceOrder> searchAll(@Param("search") String search, @Param("plateSearch") String plateSearch,
            Pageable pageable);

    @Query("SELECT so FROM ServiceOrder so WHERE so.status = :status AND (" +
            "LOWER(so.client.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(so.vehicle.licensePlate) LIKE LOWER(CONCAT('%', :plateSearch, '%')) OR " +
            "LOWER(so.vehicle.model) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<ServiceOrder> searchWithStatus(@Param("search") String search, @Param("plateSearch") String plateSearch,
            @Param("status") ServiceOrderStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT so FROM ServiceOrder so WHERE so.id = :id")
    Optional<ServiceOrder> findByIdWithLock(@Param("id") Long id);
}
