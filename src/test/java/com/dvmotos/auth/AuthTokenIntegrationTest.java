package com.dvmotos.auth;

import com.dvmotos.IntegrationTest;
import com.dvmotos.user.Role;
import com.dvmotos.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthTokenIntegrationTest extends IntegrationTest {

    private User operator;

    @BeforeEach
    void setUp() {
        operator = createUser("auth-operator@test.com", Role.OPERADOR);
    }

    @Nested
    @DisplayName("POST /auth/login")
    class Login {

        @Test
        @DisplayName("não deve permitir login de usuário desativado")
        void shouldRejectLoginForDeactivatedUser() throws Exception {
            operator.setActive(false);
            operator = userRepository.save(operator);

            mockMvc.perform(post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"email": "auth-operator@test.com", "password": "secret123"}
                            """))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("E-mail ou senha incorretos"));
        }

        @Test
        @DisplayName("deve permitir login com credenciais em maiúsculo")
        void shouldLoginWithUpperCaseCredentials() throws Exception {
            mockMvc.perform(post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"email": "AUTH-OPERATOR@TEST.COM", "password": "secret123"}
                            """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.email").value("auth-operator@test.com"));
        }
    }

    @Nested
    @DisplayName("POST /auth/refresh")
    class Refresh {

        @Test
        @DisplayName("deve renovar a sessão com o token de renovação")
        void shouldRefreshWithRefreshToken() throws Exception {
            refresh(jwtService.generateRefreshToken(operator))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty());
        }

        @Test
        @DisplayName("não deve renovar a sessão de usuário desativado")
        void shouldNotRefreshForDeactivatedUser() throws Exception {
            String refreshToken = jwtService.generateRefreshToken(operator);
            operator.setActive(false);
            operator = userRepository.save(operator);

            refresh(refreshToken).andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("não deve aceitar o token de acesso para renovar a sessão")
        void shouldRejectAccessTokenOnRefresh() throws Exception {
            refresh(jwtService.generateToken(operator)).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("token de acesso")
    class AccessToken {

        @Test
        @DisplayName("deve recusar a primeira requisição após a desativação")
        void shouldRejectFirstRequestAfterDeactivation() throws Exception {
            String token = jwtService.generateToken(operator);
            getCategories(token).andExpect(status().isOk());

            mockMvc.perform(patch("/users/" + operator.getId() + "/toggle-status")
                    .header("Authorization", bearer(admin)))
                    .andExpect(status().isOk());

            getCategories(token).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("não deve aceitar o token de renovação como token de acesso")
        void shouldRejectRefreshTokenAsAccessToken() throws Exception {
            getCategories(jwtService.generateRefreshToken(operator))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("deve responder acesso negado quando o perfil não permite a ação")
        void shouldReturnForbiddenForActionNotAllowedByRole() throws Exception {
            mockMvc.perform(get("/users").header("Authorization", bearer(operator)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error").value("Acesso negado"));
        }
    }

    @Nested
    @DisplayName("POST /users")
    class CreateUser {

        @Test
        @DisplayName("deve recusar usuário já existente com e-mail em maiúsculas")
        void shouldReturnBadRequestForExistUserCreateWithUpperCaseCredentials() throws Exception {
            mockMvc.perform(post("/users")
                    .header("Authorization", bearer(admin))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                            """
                                    {"name": "auth", "email": "AUTH-OPERATOR@TEST.COM", "password": "Secret123.", "role": "OPERADOR"}
                                    """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("E-mail já cadastrado"));
        }
    }

    private ResultActions getCategories(String token) throws Exception {
        return mockMvc.perform(get("/categories").header("Authorization", "Bearer " + token));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/auth/refresh").param("refreshToken", refreshToken));
    }
}
