package com.dvmotos.dto.response;

import com.dvmotos.entity.ServiceOrder;
import com.dvmotos.entity.ServiceOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Builder;

@Builder
public record ServiceOrderResponse(
        Long id,
        Long clientId,
        String clientName,
        Long vehicleId,
        String vehiclePlate,
        String vehicleModel,
        Long userId,
        String userName,
        ServiceOrderStatus status,
        Integer entryMileage,
        BigDecimal servicesAmount,
        BigDecimal partsAmount,
        BigDecimal discountAmount,
        BigDecimal totalAmount,
        String notes,
        LocalDateTime createdAt,
        LocalDateTime completedAt,
        List<ServiceOrderItemResponse> items) {

    public static ServiceOrderResponse fromEntity(ServiceOrder so) {
        return ServiceOrderResponse.builder()
                .id(so.getId())
                .clientId(so.getClient().getId())
                .clientName(so.getClient().getName())
                .vehicleId(so.getVehicle().getId())
                .vehiclePlate(so.getVehicle().getLicensePlate())
                .vehicleModel(so.getVehicle().getBrand() + " " + so.getVehicle().getModel())
                .userId(so.getUser().getId())
                .userName(so.getUser().getName())
                .status(so.getStatus())
                .entryMileage(so.getEntryMileage())
                .servicesAmount(so.getServicesAmount())
                .partsAmount(so.getPartsAmount())
                .discountAmount(so.getDiscountAmount())
                .totalAmount(so.getTotalAmount())
                .notes(so.getNotes())
                .createdAt(so.getCreatedAt())
                .completedAt(so.getCompletedAt())
                .items(so.getItems().stream()
                        .map(ServiceOrderItemResponse::fromEntity)
                        .collect(Collectors.toList()))
                .build();
    }
}
