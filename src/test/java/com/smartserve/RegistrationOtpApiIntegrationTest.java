package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartserve.entity.EmailVerificationRecord;
import com.smartserve.repository.EmailVerificationRecordRepository;
import com.smartserve.service.RegistrationOtpEmailService;
import com.smartserve.util.SecureHashUtil;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-registration-otp-api-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class RegistrationOtpApiIntegrationTest {
    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired private EmailVerificationRecordRepository verificationRecords;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @MockitoBean private RegistrationOtpEmailService emailService;

    @Test
    void publicSendAndVerifyEndpointsReturnProofWithoutDisclosingOtp() throws Exception {
        String email = "Otp-" + UUID.randomUUID() + "@Example.test";
        String normalizedEmail = email.toLowerCase(java.util.Locale.ROOT);
        AtomicReference<String> deliveredOtp = new AtomicReference<>();
        doAnswer(invocation -> {
            deliveredOtp.set(invocation.getArgument(1, String.class));
            return null;
        }).when(emailService).sendRegistrationOtp(eq(normalizedEmail), anyString());

        String sendResponse = mockMvc.perform(post("/api/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();

        assertNotNull(deliveredOtp.get());
        assertTrue(deliveredOtp.get().matches("[0-9]{6}"));
        org.junit.jupiter.api.Assertions.assertFalse(sendResponse.contains(deliveredOtp.get()));
        var savedRecords = verificationRecords.findAll().stream()
                .filter(record -> normalizedEmail.equals(record.getEmail())).toList();
        EmailVerificationRecord otpRecord = savedRecords.stream()
                .filter(record -> passwordEncoder.matches(deliveredOtp.get(), record.getTokenHash()))
                .findFirst().orElseThrow();
        assertNotEquals(deliveredOtp.get(), otpRecord.getTokenHash());
        assertTrue(passwordEncoder.matches(deliveredOtp.get(), otpRecord.getTokenHash()));

        JsonNode verificationResponse = objectMapper.readTree(mockMvc.perform(post("/api/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + normalizedEmail + "\",\"otp\":\"" + deliveredOtp.get() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.registrationVerificationToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString());

        String proof = verificationResponse.path("data").path("registrationVerificationToken").asText();
        assertNotEquals(deliveredOtp.get(), proof);
        var verifiedRecords = verificationRecords.findAll().stream()
                .filter(record -> normalizedEmail.equals(record.getEmail())).toList();
        EmailVerificationRecord verifiedOtpRecord = verifiedRecords.stream()
                .filter(record -> passwordEncoder.matches(deliveredOtp.get(), record.getTokenHash()))
                .findFirst().orElseThrow();
        assertTrue(verifiedOtpRecord.getRevoked());
        assertNotNull(verifiedOtpRecord.getConsumedAt());
        EmailVerificationRecord proofRecord = verifiedRecords.stream()
                .filter(record -> SecureHashUtil.sha256(proof).equals(record.getTokenHash()))
                .findFirst().orElseThrow();
        assertEquals(SecureHashUtil.sha256(proof), proofRecord.getTokenHash());
    }

    @Test
    void verifyRejectsIncorrectCodeAndSendEnforcesCooldownAtHttpBoundary() throws Exception {
        String email = "otp-limit-" + UUID.randomUUID() + "@example.test";
        doAnswer(invocation -> null).when(emailService).sendRegistrationOtp(eq(email), anyString());
        String sendRequest = "{\"email\":\"" + email + "\"}";

        mockMvc.perform(post("/api/auth/send-otp").contentType(MediaType.APPLICATION_JSON).content(sendRequest))
                .andExpect(status().isAccepted());
        mockMvc.perform(post("/api/auth/verify-otp").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\"000000\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/resend-otp").contentType(MediaType.APPLICATION_JSON).content(sendRequest))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void sendRejectsMalformedEmailAtHttpBoundary() throws Exception {
        mockMvc.perform(post("/api/auth/send-otp").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
    }
}