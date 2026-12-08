package com.example.gradingsystem;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("notification")
class NotificationSecurityIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void websocketHandshakeEndpointIsNotBlockedByDefaultAuthentication() throws Exception {
        mockMvc.perform(get("/ws"))
                .andExpect(status().isBadRequest());
    }
}
