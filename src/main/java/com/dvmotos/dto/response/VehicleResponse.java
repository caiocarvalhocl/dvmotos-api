package com.dvmotos.dto.response;

import com.dvmotos.entity.Vehicle;
import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record VehicleResponse(
        Long id,
        Long clientId,
        String clientName,
        String licensePlate,
        String brand,
        String model,
        String year,
        String color,
        String chassisNumber,
        Integer currentMileage,
        String notes,
        Boolean active,
        LocalDateTime createdAt) {

    public static VehicleResponse fromEntity(Vehicle vehicle) {
        return VehicleResponse.builder()
                .id(vehicle.getId()).clientId(vehicle.getClient().getId())
                .clientName(vehicle.getClient().getName()).licensePlate(vehicle.getLicensePlate())
                .brand(vehicle.getBrand()).model(vehicle.getModel()).year(vehicle.getYear())
                .color(vehicle.getColor()).chassisNumber(vehicle.getChassisNumber())
                .currentMileage(vehicle.getCurrentMileage()).notes(vehicle.getNotes())
                .active(vehicle.getActive()).createdAt(vehicle.getCreatedAt())
                .build();
    }
}
