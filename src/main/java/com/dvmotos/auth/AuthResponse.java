package com.dvmotos.auth;

import com.dvmotos.user.UserResponse;
import lombok.Builder;

@Builder
public record AuthResponse(
        String token,
        String refreshToken,
        String type,
        Long expiresIn,
        UserResponse user) {
}
