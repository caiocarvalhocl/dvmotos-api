package com.dvmotos.exception;

import com.dvmotos.auth.JwtService;
import com.dvmotos.product.ProductService;
import com.dvmotos.user.Role;
import com.dvmotos.user.User;
import com.dvmotos.user.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoSpyBean
    private ProductService productService;

    @Value("${jwt.secret}")
    private String secret;

    private User admin;

    @BeforeEach
    void setUp() {
        admin = userRepository.save(User.builder()
                .name("Errors")
                .email("errors-admin@test.com")
                .passwordHash(passwordEncoder.encode("secret123"))
                .role(Role.ADMIN)
                .active(true)
                .build());
    }

    @AfterEach
    void tearDown() {
        userRepository.delete(admin);
    }

    @ParameterizedTest
    @ValueSource(strings = { "abc", "" })
    @DisplayName("POST /auth/refresh - deve retornar 401 para token inválido")
    void shouldReturn401ForInvalidRefreshToken(String refreshToken) throws Exception {
        expectError(post("/auth/refresh").param("refreshToken", refreshToken), 401,
                "Refresh token inválido ou expirado");
    }

    @Test
    @DisplayName("POST /auth/refresh - deve retornar 401 para token vencido")
    void shouldReturn401ForExpiredRefreshToken() throws Exception {
        String expired = Jwts.builder()
                .claim("type", "refresh")
                .subject(admin.getUsername())
                .expiration(new Date(System.currentTimeMillis() - 1000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)), Jwts.SIG.HS256)
                .compact();

        expectError(post("/auth/refresh").param("refreshToken", expired), 401,
                "Refresh token inválido ou expirado");
    }

    @Test
    @DisplayName("POST /auth/refresh - deve retornar 401 quando o usuário do token não existe")
    void shouldReturn401ForRefreshTokenOfUnknownUser() throws Exception {
        User unknown = User.builder().email("unknown@test.com").role(Role.ADMIN).build();

        expectError(post("/auth/refresh").param("refreshToken", jwtService.generateRefreshToken(unknown)), 401,
                "Refresh token inválido ou expirado");
    }

    @Test
    @DisplayName("deve retornar 400 para JSON mal formado")
    void shouldReturn400ForMalformedJson() throws Exception {
        expectError(authenticated(post("/clients"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": "), 400,
                "Não foi possível processar a requisição. Verifique os dados enviados.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "/products/abc", "/clients/abc", "/service-orders/count",
            "/service-orders/count?status=nope" })
    @DisplayName("deve retornar 400 para parâmetro ausente ou inválido")
    void shouldReturn400ForInvalidParameter(String url) throws Exception {
        expectError(authenticated(get(url)), 400,
                "Não foi possível processar a requisição. Verifique os dados enviados.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "/products?sort=nope", "/products?active=true&sort=nope",
            "/products?search=a&sort=nope", "/products?search=a&active=true&sort=nope",
            "/clients?search=a&sort=nope", "/categories?search=a&sort=nope", "/vehicles?search=a&sort=nope",
            "/users?search=a&sort=nope", "/service-orders?sort=nope", "/service-orders?search=a&sort=nope",
            "/service-orders/vehicle/1?sort=nope", "/products/1/stock/history?sort=nope",
            "/products?sort=name.nope", "/products?search=a&sort=name.nope",
            "/service-orders?search=a&sort=client.nope", "/products?sort=length(name)",
            "/products?search=a&sort=length(name)" })
    @DisplayName("deve retornar 400 para campo de ordenação inválido")
    void shouldReturn400ForInvalidSort(String url) throws Exception {
        expectError(authenticated(get(url)), 400, "Campo de ordenação inválido");
    }

    @Test
    @DisplayName("deve manter os erros por campo na validação")
    void shouldKeepFieldErrorsOnValidation() throws Exception {
        expectError(authenticated(post("/clients"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"), 400, "Campos inválidos")
                .andExpect(jsonPath("$.errors.name").isNotEmpty());
    }

    @Test
    @DisplayName("deve retornar 404 para rota inexistente")
    void shouldReturn404ForUnknownRoute() throws Exception {
        expectError(authenticated(get("/nope")), 404, "Rota não encontrada");
    }

    @ParameterizedTest
    @ValueSource(strings = { "/products", "/service-orders/1" })
    @DisplayName("deve retornar 405 para método não suportado")
    void shouldReturn405ForUnsupportedMethod(String url) throws Exception {
        expectError(authenticated(delete(url)), 405, "Método HTTP não suportado para esta rota")
                .andExpect(header().exists("Allow"));
    }

    @Test
    @DisplayName("deve retornar 415 para tipo de conteúdo não suportado")
    void shouldReturn415ForUnsupportedMediaType() throws Exception {
        expectError(authenticated(post("/clients")).contentType(MediaType.TEXT_PLAIN).content("abc"), 415,
                "Envie o conteúdo da requisição em um formato suportado");
    }

    @Test
    @DisplayName("deve retornar 500 e registrar no log um erro inesperado")
    void shouldReturn500AndLogUnexpectedError(CapturedOutput output) throws Exception {
        doThrow(new IllegalStateException("detalhe interno")).when(productService).findLowStock();

        expectError(authenticated(get("/products/low-stock")), 500,
                "Ocorreu um erro inesperado. Tente novamente mais tarde.");

        assertThat(output).contains("java.lang.IllegalStateException: detalhe interno", "\tat ");
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + jwtService.generateToken(admin));
    }

    private ResultActions expectError(MockHttpServletRequestBuilder request, int status, String message)
            throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.error").isNotEmpty())
                .andExpect(jsonPath("$.message").value(message));
    }
}
