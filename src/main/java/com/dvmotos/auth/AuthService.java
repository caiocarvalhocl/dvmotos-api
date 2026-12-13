package com.dvmotos.auth;

import com.dvmotos.exception.BusinessException;
import com.dvmotos.exception.InvalidTokenException;
import com.dvmotos.user.User;
import com.dvmotos.user.UserRepository;
import com.dvmotos.user.UserResponse;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public AuthResponse login(LoginRequest request) {
        authenticationManager
                .authenticate(new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        String token = jwtService.generateToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);
        return AuthResponse.builder()
                .token(token).refreshToken(refreshToken).type("Bearer")
                .expiresIn(jwtService.getJwtExpiration()).user(UserResponse.fromEntity(user)).build();
    }

    public AuthResponse refreshToken(String refreshToken) {
        String email;
        try {
            email = jwtService.extractUsername(refreshToken);
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("Token de renovação inválido ou expirado");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new InvalidTokenException("Token de renovação inválido ou expirado"));

        if (!user.isEnabled()) {
            throw new BusinessException("Usuário inativo. Contate o administrador.");
        }

        if (jwtService.isTokenValid(refreshToken, user, jwtService.getTypeRefresh())) {
            String newToken = jwtService.generateToken(user);
            return AuthResponse.builder()
                    .token(newToken).refreshToken(refreshToken).type("Bearer")
                    .expiresIn(jwtService.getJwtExpiration()).user(UserResponse.fromEntity(user)).build();
        }
        throw new InvalidTokenException("Token de renovação inválido ou expirado");
    }
}
