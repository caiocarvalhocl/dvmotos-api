package com.dvmotos.dto.request;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {
    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email")
    private String email;
    @NotBlank(message = "Password is required")
    private String password;

    public void setEmail(String email) {
        this.email = email == null ? null : email.toLowerCase(Locale.ROOT).trim();
    }
}
