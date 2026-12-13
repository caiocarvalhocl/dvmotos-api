package com.dvmotos.dto.response;

import lombok.Builder;

@Builder
public record AuthResponse(
        String token,
        String refreshToken,
        String type,
        Long expiresIn,
        UserResponse user) {
}
