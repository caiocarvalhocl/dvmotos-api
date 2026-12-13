package com.dvmotos.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangeMyPasswordRequest(
        @NotNull(message = "A senha atual é obrigatória") String currentPassword,
        @NotNull(message = "A nova senha é obrigatória") @Size(min = 6, message = "A nova senha deve ter no mínimo 6 caracteres") String newPassword) {
}
