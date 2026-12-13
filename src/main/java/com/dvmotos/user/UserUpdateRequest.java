package com.dvmotos.user;

import java.util.Locale;


import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder(toBuilder = true)
public record UserUpdateRequest(
        @NotBlank(message = "Nome é obrigatório") String name,
        @NotBlank(message = "E-mail é obrigatório") @Email(message = "E-mail inválido") String email,
        Role role) {

    public UserUpdateRequest {
        email = email == null ? null : email.toLowerCase(Locale.ROOT).trim();
    }
}
