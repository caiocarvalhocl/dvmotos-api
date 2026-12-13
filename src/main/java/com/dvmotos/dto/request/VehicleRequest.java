package com.dvmotos.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder(toBuilder = true)
public record VehicleRequest(
        @NotNull(message = "Client is required") Long clientId,
        @NotBlank(message = "License plate is required") @Size(max = 10) @Pattern(regexp = "^(?:[A-Z]{3}-?\\d{4}|[A-Z]{3}\\d[A-Z]\\d{2})$", flags = Pattern.Flag.CASE_INSENSITIVE, message = "Invalid license plate format. Use ABC-1234 or ABC1D23") String licensePlate,
        @NotBlank(message = "Brand is required") @Size(max = 50) String brand,
        @NotBlank(message = "Model is required") @Size(max = 50) String model,
        @Size(max = 4) String year,
        @Size(max = 30) String color,
        @Size(max = 30) String chassisNumber,
        @PositiveOrZero(message = "A quilometragem não pode ser negativa") Integer currentMileage,
        String notes) {

    public VehicleRequest {
        chassisNumber = chassisNumber == null || chassisNumber.isBlank() ? null : chassisNumber;
    }
}
