package com.dvmotos.user;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder(toBuilder = true)
public record UserRequest(
        @NotBlank(message = "Nome é obrigatório") @Size(min = 3, max = 100, message = "Nome deve ter entre 3 e 100 caracteres") String name,
        @NotBlank(message = "E-mail é obrigatório") @Email(message = "E-mail inválido") String email,
        @Size(min = 6, message = "Senha deve ter no mínimo 6 caracteres") String password,
        Role role) {

    public UserRequest {
        email = email == null ? null : email.toLowerCase(Locale.ROOT).trim();
        name = name == null ? null : name.trim();
    }
}
