package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.RefreshTokenRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.util.SecureHashUtil;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-auth-session-api-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class AuthenticationSessionApiIntegrationTest {
    private static final String PASSWORD = "SessionApiTest@123";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private RefreshTokenRepository refreshTokens;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @Test
    void refreshRotatesTokensAndRejectsReplayAndPreviousAccessToken() throws Exception {
        User user = createUser();
        JsonNode login = login(user.getEmail());
        String oldAccessToken = login.path("data").path("accessToken").asText();
        String oldRefreshToken = login.path("data").path("refreshToken").asText();
        String sessionExpiry = login.path("data").path("sessionExpiresAt").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldAccessToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(user.getId()))
                .andExpect(jsonPath("$.data.email").value(user.getEmail()));

        JsonNode rotated = objectMapper.readTree(mockMvc.perform(post("/api/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + oldRefreshToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString());
        String newAccessToken = rotated.path("data").path("accessToken").asText();
        String newRefreshToken = rotated.path("data").path("refreshToken").asText();

        assertNotEquals(oldAccessToken, newAccessToken);
        assertNotEquals(oldRefreshToken, newRefreshToken);
        Duration expiryDifference = Duration.between(Instant.parse(sessionExpiry),
                Instant.parse(rotated.path("data").path("sessionExpiresAt").asText())).abs();
        assertTrue(expiryDifference.compareTo(Duration.ofNanos(1_000)) <= 0,
                "Refresh must preserve the original session expiry within database timestamp precision");
        var storedTokens = refreshTokens.findAllByUserId(user.getId());
        assertTrue(storedTokens.stream().anyMatch(token -> token.getRevoked()
                && token.getToken().equals(SecureHashUtil.sha256(oldRefreshToken))));
        assertTrue(storedTokens.stream().anyMatch(token -> !token.getRevoked()
                && token.getToken().equals(SecureHashUtil.sha256(newRefreshToken))));

        mockMvc.perform(post("/api/auth/refresh-token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + oldRefreshToken + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldAccessToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(newAccessToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(user.getId()));
    }

    @Test
    void logoutRevokesCurrentAccessAndRefreshSession() throws Exception {
        User user = createUser();
        JsonNode login = login(user.getEmail());
        String accessToken = login.path("data").path("accessToken").asText();
        String refreshToken = login.path("data").path("refreshToken").asText();

        mockMvc.perform(post("/api/auth/logout").header("Authorization", bearer(accessToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(accessToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh-token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void currentUserRequiresAnAuthenticatedSession() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    private JsonNode login(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private User createUser() {
        Role role = roles.findByName(RoleName.USER).orElseThrow();
        User user = new User();
        user.setFullName("Session API User");
        user.setEmail("session-api-" + UUID.randomUUID() + "@example.test");
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setIsActive(true);
        return users.saveAndFlush(user);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}