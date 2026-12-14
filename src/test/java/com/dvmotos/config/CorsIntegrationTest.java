package com.dvmotos.config;

import com.dvmotos.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "cors.allowed-origins=http://192.168.0.10")
class CorsIntegrationTest extends IntegrationTest {

    @Test
    @DisplayName("deve aceitar a origem configurada")
    void shouldAllowConfiguredOrigin() throws Exception {
        mockMvc.perform(options("/auth/login").header("Origin", "http://192.168.0.10")
                .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://192.168.0.10"));
    }

    @Test
    @DisplayName("deve recusar origem não configurada")
    void shouldRejectNotConfiguredOrigin() throws Exception {
        mockMvc.perform(options("/auth/login").header("Origin", "http://192.168.0.11")
                .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
