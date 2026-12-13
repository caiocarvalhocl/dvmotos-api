package com.dvmotos.serviceorder;

import jakarta.validation.constraints.NotBlank;

public record ServiceOrderStatusRequest(
        @NotBlank(message = "Campo 'status' é obrigatório") String status) {
}
