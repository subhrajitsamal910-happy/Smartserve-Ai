package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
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
import com.smartserve.entity.EmailVerificationRecord;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.CustomerProfileRepository;
import com.smartserve.repository.EmailVerificationRecordRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.RegistrationOtpEmailService;
import com.smartserve.util.SecureHashUtil;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-customer-registration-api-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class CustomerRegistrationApiIntegrationTest {
    private static final String PASSWORD = "CustomerRegister@123";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private CustomerProfileRepository profiles;
    @Autowired private EmailVerificationRecordRepository verificationRecords;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @MockitoBean private RegistrationOtpEmailService emailService;

    @Test
    void validRegistrationConsumesRealOtpProofAndCreatesSafeUserAndProfile() throws Exception {
        String email = uniqueEmail("customer-register");
        String proof = verifiedProof(email);
        assertFalse(users.existsByEmail(email));

        String request = customerRequest("Verified Customer", email, proof)
                .replace("\"registrationVerificationToken\":\"" + proof + "\"",
                        "\"registrationVerificationToken\":\"" + proof + "\",\"userId\":999,\"role\":\"ADMIN\"");
        MvcResult result = mockMvc.perform(post("/api/auth/customer/register")
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.registrationVerificationToken").doesNotExist())
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        long userId = response.path("data").path("id").asLong();
        User user = users.findById(userId).orElseThrow();
        assertEquals(email, user.getEmail());
        assertNotEquals(PASSWORD, user.getPassword());
        assertTrue(passwordEncoder.matches(PASSWORD, user.getPassword()));
        assertEquals(roles.findByName(RoleName.USER).orElseThrow().getId(), user.getRole().getId());

        var profile = profiles.findByUserId(userId).orElseThrow();
        assertEquals(userId, profile.getUser().getId());
        assertEquals("123 Customer Street", profile.getAddress());
        assertEquals("9876543211", profile.getAlternateMobileNumber());

        EmailVerificationRecord consumedProof = verificationRecords.findAll().stream()
                .filter(record -> email.equals(record.getEmail()))
                .filter(record -> SecureHashUtil.sha256(proof).equals(record.getTokenHash()))
                .findFirst().orElseThrow();
        assertNotNull(consumedProof.getConsumedAt());
    }

    @Test
    void missingInvalidAndExpiredProofsDoNotCreateUsersOrProfiles() throws Exception {
        long usersBefore = users.count();
        long profilesBefore = profiles.count();
        String missingProofEmail = uniqueEmail("missing-proof");
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON)
                        .content(customerRequest("Missing Proof", missingProofEmail, "")))
                .andExpect(status().isBadRequest());

        String invalidProofEmail = uniqueEmail("invalid-proof");
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON)
                        .content(customerRequest("Invalid Proof", invalidProofEmail, "not-a-real-proof")))
                .andExpect(status().isBadRequest());

        String expiredEmail = uniqueEmail("expired-proof");
        String expiredProof = "expired-" + UUID.randomUUID();
        seedProof(expiredEmail, expiredProof, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON)
                        .content(customerRequest("Expired Proof", expiredEmail, expiredProof)))
                .andExpect(status().isBadRequest());

        assertNoAccountCreated(usersBefore, profilesBefore, missingProofEmail, invalidProofEmail, expiredEmail);
    }

    @Test
    void registrationProofCannotBeReusedAndDuplicateEmailIsRejected() throws Exception {
        long usersBefore = users.count();
        long profilesBefore = profiles.count();
        String email = uniqueEmail("reused-proof");
        String proof = verifiedProof(email);
        String request = customerRequest("Single Use Customer", email, proof);
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated());

        String otherEmail = uniqueEmail("proof-transfer");
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON)
                        .content(customerRequest("Transferred Proof", otherEmail, proof)))
                .andExpect(status().isBadRequest());
        assertFalse(users.existsByEmail(otherEmail));
        assertEquals(usersBefore + 1, users.count());
        assertEquals(profilesBefore + 1, profiles.count());

        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict());
        assertEquals(usersBefore + 1, users.count());
        assertEquals(profilesBefore + 1, profiles.count());

        String duplicateEmail = uniqueEmail("duplicate-email");
        createExistingCustomer(duplicateEmail);
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON)
                        .content(customerRequest("Duplicate Customer", duplicateEmail, "unused-proof")))
                .andExpect(status().isConflict());
        assertEquals(profilesBefore + 1, profiles.count());
    }

    @Test
    void requestValidationRejectsMissingFieldsInvalidEmailAndMalformedJson() throws Exception {
        long profilesBefore = profiles.count();
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON)
                        .content(customerRequest("Bad Email", "not-an-email", "proof")))
                .andExpect(status().isBadRequest());

        String malformed = "{\"fullName\":\"Incomplete\",\"mobileNumber\":";
        mockMvc.perform(post("/api/auth/customer/register").contentType(MediaType.APPLICATION_JSON).content(malformed))
                .andExpect(status().isBadRequest());
        assertFalse(users.existsByEmail("not-an-email"));
        assertEquals(profilesBefore, profiles.count());
    }

    private String verifiedProof(String email) throws Exception {
        AtomicReference<String> deliveredOtp = new AtomicReference<>();
        doAnswer(invocation -> {
            deliveredOtp.set(invocation.getArgument(1, String.class));
            return null;
        }).when(emailService).sendRegistrationOtp(eq(email), anyString());

        mockMvc.perform(post("/api/auth/send-otp").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        assertNotNull(deliveredOtp.get());

        JsonNode verified = objectMapper.readTree(mockMvc.perform(post("/api/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"otp\":\"" + deliveredOtp.get() + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return verified.path("data").path("registrationVerificationToken").asText();
    }

    private void seedProof(String email, String proof, LocalDateTime expiresAt) {
        EmailVerificationRecord record = new EmailVerificationRecord();
        record.setEmail(email);
        record.setTokenHash(SecureHashUtil.sha256(proof));
        record.setExpiresAt(expiresAt);
        record.setConsumedAt(null);
        record.setRevoked(false);
        record.setAttempts(0);
        verificationRecords.saveAndFlush(record);
    }

    private String customerRequest(String name, String email, String proof) {
        return "{\"fullName\":\"" + name + "\",\"mobileNumber\":\"9876543210\",\"email\":\"" + email
                + "\",\"alternateMobileNumber\":\"9876543211\",\"address\":\"123 Customer Street\","
                + "\"password\":\"" + PASSWORD + "\",\"confirmPassword\":\"" + PASSWORD
                + "\",\"registrationVerificationToken\":\"" + proof + "\"}";
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.test";
    }

    private void assertNoAccountCreated(long usersBefore, long profilesBefore, String... emails) {
        for (String email : emails) assertFalse(users.existsByEmail(email));
        assertEquals(usersBefore, users.count());
        assertEquals(profilesBefore, profiles.count());
    }

    private void createExistingCustomer(String email) {
        Role role = roles.findByName(RoleName.USER).orElseThrow();
        User user = new User();
        user.setFullName("Existing Customer");
        user.setEmail(email);
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setIsActive(true);
        users.saveAndFlush(user);
    }
}