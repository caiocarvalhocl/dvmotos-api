package com.dvmotos.serviceorder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Builder;

@Builder(toBuilder = true)
public record ServiceOrderRequest(
        @NotNull(message = "Cliente é obrigatório") Long clientId,
        @NotNull(message = "Veículo é obrigatório") Long vehicleId,
        @PositiveOrZero(message = "A quilometragem não pode ser negativa") Integer entryMileage,
        @Size(max = 2000, message = "Observações devem ter no máximo 2000 caracteres") String notes,
        @DecimalMin(value = "0.00", message = "Desconto deve ser positivo") BigDecimal discountAmount,
        @Valid List<ServiceOrderItemRequest> items) {

    public ServiceOrderRequest {
        discountAmount = discountAmount == null ? BigDecimal.ZERO : discountAmount;
        items = items == null ? new ArrayList<>() : items;
    }
}
