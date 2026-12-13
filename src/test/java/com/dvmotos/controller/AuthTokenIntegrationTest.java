package com.dvmotos.controller;

import com.dvmotos.entity.Role;
import com.dvmotos.entity.User;
import com.dvmotos.repository.UserRepository;
import com.dvmotos.security.JwtService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthTokenIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User admin;
    private User operator;

    @BeforeEach
    void setUp() {
        admin = save("auth-admin@test.com", Role.ADMIN);
        operator = save("auth-operator@test.com", Role.OPERADOR);
    }

    @AfterEach
    void tearDown() {
        userRepository.delete(operator);
        userRepository.delete(admin);
    }

    @Test
    @DisplayName("deve recusar a primeira requisição após a desativação")
    void shouldRejectFirstRequestAfterDeactivation() throws Exception {
        String token = jwtService.generateToken(operator);
        getCategories(token).andExpect(status().isOk());

        mockMvc.perform(patch("/users/" + operator.getId() + "/toggle-status")
                .header("Authorization", "Bearer " + jwtService.generateToken(admin)))
                .andExpect(status().isOk());

        getCategories(token).andExpect(status().isUnauthorized());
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
    @DisplayName("não deve aceitar o token de renovação como token de acesso")
    void shouldRejectRefreshTokenAsAccessToken() throws Exception {
        getCategories(jwtService.generateRefreshToken(operator))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("não deve aceitar o token de acesso para renovar a sessão")
    void shouldRejectAccessTokenOnRefresh() throws Exception {
        refresh(jwtService.generateToken(operator)).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("deve renovar a sessão com o token de renovação")
    void shouldRefreshWithRefreshToken() throws Exception {
        refresh(jwtService.generateRefreshToken(operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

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
    @DisplayName("Deve permitir login com credenciais em maiúsculo")
    void shouldLoginWithUpperCaseCredentials() throws Exception {
        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "AUTH-OPERATOR@TEST.COM", "password": "secret123"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("auth-operator@test.com"));
    }

    @Test
    @DisplayName("Deve recusar criar usuario ja existente com credenciais em maiúsculo")
    void shouldReturnBadRequestForExistUserCreateWithUpperCaseCredentials() throws Exception {
        mockMvc.perform(post("/users")
                .header("Authorization", "Bearer " + jwtService.generateToken(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                        """
                                {"name": "auth", "email": "AUTH-OPERATOR@TEST.COM", "password": "Secret123.", "role": "OPERADOR"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("E-mail já cadastrado"));
    }

    @Test
    @DisplayName("deve responder acesso negado quando o perfil não permite a ação")
    void shouldReturnForbiddenForActionNotAllowedByRole() throws Exception {
        mockMvc.perform(get("/users").header("Authorization", "Bearer " + jwtService.generateToken(operator)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Acesso negado"));
    }

    private User save(String email, Role role) {
        return userRepository.save(User.builder()
                .name(email)
                .email(email)
                .passwordHash(passwordEncoder.encode("secret123"))
                .role(role)
                .active(true)
                .build());
    }

    private ResultActions getCategories(String token) throws Exception {
        return mockMvc.perform(get("/categories").header("Authorization", "Bearer " + token));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/auth/refresh").param("refreshToken", refreshToken));
    }
}
