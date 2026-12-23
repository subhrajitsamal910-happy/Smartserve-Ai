package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.RegistrationOtpEmailService;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-password-reset-api-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class PasswordResetApiIntegrationTest {
    private static final String OLD_PASSWORD = "OldPassword@123";
    private static final String NEW_PASSWORD = "NewPassword@123";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @MockitoBean private RegistrationOtpEmailService emailService;

    @Test
    void passwordResetHttpFlowConsumesGrantAndRevokesExistingSessions() throws Exception {
        User user = createUser();
        JsonNode login = login(user.getEmail(), OLD_PASSWORD);
        String oldAccessToken = login.path("data").path("accessToken").asText();
        String oldRefreshToken = login.path("data").path("refreshToken").asText();
        AtomicReference<String> deliveredOtp = new AtomicReference<>();
        doAnswer(invocation -> {
            deliveredOtp.set(invocation.getArgument(1, String.class));
            return null;
        }).when(emailService).sendPasswordResetOtp(eq(user.getEmail()), anyString());

        String forgotResponse = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn().getResponse().getContentAsString();
        assertNotNull(deliveredOtp.get());
        assertTrue(deliveredOtp.get().matches("[0-9]{6}"));
        assertFalse(forgotResponse.contains(deliveredOtp.get()));

        JsonNode verification = objectMapper.readTree(mockMvc.perform(post("/api/auth/verify-reset-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\",\"otp\":\"" + deliveredOtp.get() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resetToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString());
        String resetToken = verification.path("data").path("resetToken").asText();
        assertNotEquals(deliveredOtp.get(), resetToken);

        String resetRequest = "{\"resetToken\":\"" + resetToken + "\",\"newPassword\":\"" + NEW_PASSWORD
                + "\",\"confirmPassword\":\"" + NEW_PASSWORD + "\"}";
        mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content(resetRequest))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        assertTrue(passwordEncoder.matches(NEW_PASSWORD, users.findById(user.getId()).orElseThrow().getPassword()));

        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(oldAccessToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh-token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + oldRefreshToken + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON).content(resetRequest))
                .andExpect(status().isBadRequest());
        login(user.getEmail(), NEW_PASSWORD);
    }

    @Test
    void forgotPasswordUsesGenericResponseForUnknownAddress() throws Exception {
        String unknownEmail = "unknown-" + UUID.randomUUID() + "@example.test";
        mockMvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + unknownEmail + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message")
                        .value("If the address is eligible, a password reset code will be sent."));
        verify(emailService, never()).sendPasswordResetOtp(eq(unknownEmail), anyString());
    }

    @Test
    void passwordResetEndpointsRejectMalformedRequestsAndIncorrectOtp() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resetToken\":\"invalid\",\"newPassword\":\"" + NEW_PASSWORD
                                + "\",\"confirmPassword\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isBadRequest());
    }

    private JsonNode login(String email, String password) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private User createUser() {
        Role role = roles.findByName(RoleName.USER).orElseThrow();
        User user = new User();
        user.setFullName("Password Reset User");
        user.setEmail("password-reset-" + UUID.randomUUID() + "@example.test");
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode(OLD_PASSWORD));
        user.setRole(role);
        user.setIsActive(true);
        return users.saveAndFlush(user);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}