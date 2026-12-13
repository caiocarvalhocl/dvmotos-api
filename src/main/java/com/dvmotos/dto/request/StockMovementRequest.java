package com.dvmotos.dto.request;

import com.dvmotos.entity.MovementType;
import jakarta.validation.constraints.*;
import lombok.Builder;

@Builder(toBuilder = true)
public record StockMovementRequest(
        @NotNull(message = "Tipo de movimentação é obrigatório")
        MovementType type,
        @NotNull(message = "Quantidade é obrigatória")
        @Min(value = 0, message = "Quantidade deve ser maior ou igual a zero")
        Integer quantity,
        @Size(max = 255, message = "Motivo deve ter no máximo 255 caracteres")
        String reason) {
}
