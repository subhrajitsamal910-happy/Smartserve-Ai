package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartserve.entity.EmailVerificationRecord;
import com.smartserve.entity.IdentityVerificationRecord;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderApprovalStatus;
import com.smartserve.entity.ProviderDocumentType;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.EmailVerificationRecordRepository;
import com.smartserve.repository.IdentityVerificationRecordRepository;
import com.smartserve.repository.ProviderDocumentRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.repository.ProviderTermsAcceptanceRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.RegistrationOtpEmailService;
import com.smartserve.util.SecureHashUtil;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "smartserve.registration.terms-version=1.0",
        "spring.datasource.url=jdbc:h2:mem:smartserve-provider-registration-api-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class ProviderRegistrationApiIntegrationTest {
    private static final Path STORAGE_ROOT = Path.of(System.getProperty("java.io.tmpdir"),
            "smartserve-provider-registration-test-" + UUID.randomUUID());
    private static final byte[] PNG_BYTES = createPng();
    private static final byte[] PDF_BYTES = "%PDF-1.4\n1 0 obj<<>>endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    private static final String PASSWORD = "ProviderRegister@123";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("smartserve.storage.local-root", () -> STORAGE_ROOT.toString());
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private ProviderProfileRepository profiles;
    @Autowired private ProviderServiceRepository services;
    @Autowired private ProviderDocumentRepository documents;
    @Autowired private ProviderTermsAcceptanceRepository termsAcceptances;
    @Autowired private IdentityVerificationRecordRepository identityRecords;
    @Autowired private EmailVerificationRecordRepository emailVerificationRecords;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @MockitoBean private RegistrationOtpEmailService emailService;

    @AfterAll
    static void removeTemporaryUploads() throws IOException {
        if (Files.exists(STORAGE_ROOT)) {
            try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (IOException ignored) { }
                });
            }
        }
    }

    @Test
    void validMultipartRegistrationCreatesPendingProviderAndRelatedRecords() throws Exception {
        String email = uniqueEmail("provider-register");
        String proof = verifiedProof(email);
        String identityReference = verifiedIdentity(email);
        Counts before = counts();

        MvcResult result = submit(email, proof, identityReference, validRequest(email, proof, identityReference),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("SERVICE_PROVIDER"))
                .andExpect(jsonPath("$.data.approvalStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.governmentIdNumber").doesNotExist())
                .andExpect(jsonPath("$.data.identityVerificationReference").doesNotExist())
                .andExpect(jsonPath("$.data.registrationVerificationToken").doesNotExist())
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        long userId = response.path("data").path("id").asLong();
        User user = users.findById(userId).orElseThrow();
        assertEquals(email, user.getEmail());
        assertEquals(roles.findByName(RoleName.SERVICE_PROVIDER).orElseThrow().getId(), user.getRole().getId());
        assertNotEquals(PASSWORD, user.getPassword());
        assertTrue(passwordEncoder.matches(PASSWORD, user.getPassword()));

        var profile = profiles.findByUserId(userId).orElseThrow();
        assertEquals(userId, profile.getUser().getId());
        assertEquals(ProviderApprovalStatus.PENDING, profile.getApprovalStatus());
        assertEquals(IdentityVerificationStatus.VERIFIED, profile.getIdentityVerificationStatus());
        assertEquals(identityReference, profile.getIdentityVerificationReference());
        assertEquals("********9012", profile.getGovernmentIdNumberMasked());
        assertEquals(1, services.findAllByProviderProfileId(profile.getId()).size());

        var providerDocuments = documents.findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId());
        assertEquals(2, providerDocuments.size());
        assertTrue(providerDocuments.stream().anyMatch(document -> document.getDocumentType() == ProviderDocumentType.PROFILE_PHOTO));
        assertTrue(providerDocuments.stream().anyMatch(document -> document.getDocumentType() == ProviderDocumentType.GOVERNMENT_ID));
        assertTrue(providerDocuments.stream().allMatch(document -> document.getProviderProfile().getId().equals(profile.getId())));
        assertTrue(providerDocuments.stream().allMatch(document -> Files.isRegularFile(STORAGE_ROOT.resolve(document.getStorageReference()))));

        var acceptance = termsAcceptances.findAll().stream()
                .filter(item -> item.getProviderProfile().getId().equals(profile.getId())).findFirst().orElseThrow();
        assertTrue(acceptance.getAccepted());
        assertEquals("1.0", acceptance.getTermsVersion());
        assertNotNull(acceptance.getAcceptedAt());
        assertEquals(before.users() + 1, users.count());
        assertEquals(before.profiles() + 1, profiles.count());
        assertEquals(before.services() + 1, services.count());
        assertEquals(before.documents() + 2, documents.count());
        assertEquals(before.terms() + 1, termsAcceptances.count());

        EmailVerificationRecord consumedProof = emailVerificationRecords.findAll().stream()
                .filter(record -> email.equals(record.getEmail()))
                .filter(record -> SecureHashUtil.sha256(proof).equals(record.getTokenHash()))
                .findFirst().orElseThrow();
        assertNotNull(consumedProof.getConsumedAt());
    }

    @Test
    void providerRegistrationRequiresBothFilesAndValidPhotoContents() throws Exception {
        String missingPhotoEmail = uniqueEmail("missing-photo");
        String missingPhotoProof = verifiedProof(missingPhotoEmail);
        String missingPhotoIdentity = verifiedIdentity(missingPhotoEmail);
        Counts beforeMissing = counts();
        submit(missingPhotoEmail, missingPhotoProof, missingPhotoIdentity,
                validRequest(missingPhotoEmail, missingPhotoProof, missingPhotoIdentity), null,
                pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeMissing);
        assertFalse(users.existsByEmail(missingPhotoEmail));

        String invalidPhotoEmail = uniqueEmail("invalid-photo");
        String invalidPhotoProof = verifiedProof(invalidPhotoEmail);
        String invalidPhotoIdentity = verifiedIdentity(invalidPhotoEmail);
        Counts beforeInvalid = counts();
        submit(invalidPhotoEmail, invalidPhotoProof, invalidPhotoIdentity,
                validRequest(invalidPhotoEmail, invalidPhotoProof, invalidPhotoIdentity),
                png("profile.png", PDF_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeInvalid);
        assertFalse(users.existsByEmail(invalidPhotoEmail));
    }

    @Test
    void oversizedPhotoAndInvalidGovernmentDocumentDoNotLeavePartialRegistration() throws Exception {
        String oversizedEmail = uniqueEmail("oversized-photo");
        String oversizedProof = verifiedProof(oversizedEmail);
        String oversizedIdentity = verifiedIdentity(oversizedEmail);
        Counts beforeOversized = counts();
        submit(oversizedEmail, oversizedProof, oversizedIdentity,
                validRequest(oversizedEmail, oversizedProof, oversizedIdentity),
                png("large.png", new byte[5 * 1024 * 1024 + 1]), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeOversized);
        assertFalse(users.existsByEmail(oversizedEmail));

        String invalidDocumentEmail = uniqueEmail("invalid-government-document");
        String invalidDocumentProof = verifiedProof(invalidDocumentEmail);
        String invalidDocumentIdentity = verifiedIdentity(invalidDocumentEmail);
        Counts beforeInvalidDocument = counts();
        submit(invalidDocumentEmail, invalidDocumentProof, invalidDocumentIdentity,
                validRequest(invalidDocumentEmail, invalidDocumentProof, invalidDocumentIdentity),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PNG_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeInvalidDocument);
        assertFalse(users.existsByEmail(invalidDocumentEmail));
    }

    @Test
    void termsMustBeAcceptedAndCurrentBeforeProviderAccountCreation() throws Exception {
        String email = uniqueEmail("terms-not-accepted");
        String proof = verifiedProof(email);
        String identityReference = verifiedIdentity(email);
        Counts before = counts();

        submit(email, proof, identityReference,
                validRequest(email, proof, identityReference).replace("\"accepted\":true", "\"accepted\":false"),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(before);
        assertFalse(users.existsByEmail(email));

        String staleTermsEmail = uniqueEmail("stale-terms");
        String staleTermsProof = verifiedProof(staleTermsEmail);
        String staleTermsIdentity = verifiedIdentity(staleTermsEmail);
        Counts beforeStale = counts();
        submit(staleTermsEmail, staleTermsProof, staleTermsIdentity,
                validRequest(staleTermsEmail, staleTermsProof, staleTermsIdentity)
                        .replace("\"termsVersion\":\"1.0\"", "\"termsVersion\":\"0.9\""),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeStale);
        assertFalse(users.existsByEmail(staleTermsEmail));

        String missingTermsEmail = uniqueEmail("missing-terms");
        String missingTermsProof = verifiedProof(missingTermsEmail);
        String missingTermsIdentity = verifiedIdentity(missingTermsEmail);
        Counts beforeMissingTerms = counts();
        submit(missingTermsEmail, missingTermsProof, missingTermsIdentity,
                validRequest(missingTermsEmail, missingTermsProof, missingTermsIdentity)
                        .replace(",\"terms\":{\"accepted\":true,\"termsVersion\":\"1.0\"}", ""),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeMissingTerms);
        assertFalse(users.existsByEmail(missingTermsEmail));
    }

    @Test
    void missingInvalidAndExpiredEmailProofsAreRejectedWithoutPartialRecords() throws Exception {
        String missingProofEmail = uniqueEmail("missing-proof");
        String missingProofIdentity = verifiedIdentity(missingProofEmail);
        Counts beforeMissing = counts();
        submit(missingProofEmail, "", missingProofIdentity,
                validRequest(missingProofEmail, "", missingProofIdentity),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeMissing);

        String invalidProofEmail = uniqueEmail("invalid-proof");
        String invalidProofIdentity = verifiedIdentity(invalidProofEmail);
        Counts beforeInvalid = counts();
        submit(invalidProofEmail, "not-a-real-proof", invalidProofIdentity,
                validRequest(invalidProofEmail, "not-a-real-proof", invalidProofIdentity),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeInvalid);

        String expiredProofEmail = uniqueEmail("expired-proof");
        String expiredProofIdentity = verifiedIdentity(expiredProofEmail);
        String expiredProof = "expired-" + UUID.randomUUID();
        seedProof(expiredProofEmail, expiredProof, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        Counts beforeExpired = counts();
        submit(expiredProofEmail, expiredProof, expiredProofIdentity,
                validRequest(expiredProofEmail, expiredProof, expiredProofIdentity),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeExpired);
        assertFalse(users.existsByEmail(missingProofEmail));
        assertFalse(users.existsByEmail(invalidProofEmail));
        assertFalse(users.existsByEmail(expiredProofEmail));

        String sourceEmail = uniqueEmail("proof-owner");
        String sourceProof = verifiedProof(sourceEmail);
        String targetEmail = uniqueEmail("proof-transfer");
        String targetIdentity = verifiedIdentity(targetEmail);
        Counts beforeTransfer = counts();
        submit(targetEmail, sourceProof, targetIdentity, validRequest(targetEmail, sourceProof, targetIdentity),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeTransfer);
        assertFalse(users.existsByEmail(targetEmail));
    }

    @Test
    void providerValidationAndDuplicateEmailRejectWithoutCreatingRelatedRows() throws Exception {
        String invalidDetailsEmail = uniqueEmail("invalid-details");
        String invalidDetailsProof = verifiedProof(invalidDetailsEmail);
        String invalidDetailsIdentity = verifiedIdentity(invalidDetailsEmail);
        Counts beforeInvalid = counts();
        submit(invalidDetailsEmail, invalidDetailsProof, invalidDetailsIdentity,
                validRequest(invalidDetailsEmail, invalidDetailsProof, invalidDetailsIdentity)
                        .replace("\"startingPrice\":75.00", "\"startingPrice\":-1.00"),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(beforeInvalid);

        String duplicateEmail = uniqueEmail("provider-duplicate");
        createExistingProvider(duplicateEmail);
        String duplicateProof = "duplicate-proof-" + UUID.randomUUID();
        seedProof(duplicateEmail, duplicateProof, LocalDateTime.now(ZoneOffset.UTC).plusMinutes(10));
        Counts beforeDuplicate = counts();
        submit(duplicateEmail, duplicateProof, "unused-identity",
                validRequest(duplicateEmail, duplicateProof, "unused-identity"),
                png("profile.png", PNG_BYTES), pdf("government.pdf", PDF_BYTES), null)
                .andExpect(status().isConflict());
        assertCountsUnchanged(beforeDuplicate);
    }

    @Test
    void malformedMultipartAndMissingGovernmentDocumentAreRejected() throws Exception {
        String email = uniqueEmail("missing-government-document");
        String proof = verifiedProof(email);
        String identity = verifiedIdentity(email);
        Counts before = counts();
        submit(email, proof, identity, validRequest(email, proof, identity), png("profile.png", PNG_BYTES), null, null)
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(before);

        MockMultipartFile missingRequest = png("profile.png", PNG_BYTES);
        mockMvc.perform(multipart("/api/auth/provider/register")
                        .file(missingRequest)
                        .file(pdf("government.pdf", PDF_BYTES)))
                .andExpect(status().isBadRequest());
        assertCountsUnchanged(before);
    }

    private org.springframework.test.web.servlet.ResultActions submit(String email, String proof,
            String identityReference, String requestJson, MockMultipartFile profilePhoto,
            MockMultipartFile governmentDocument, MockMultipartFile businessDocument) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/auth/provider/register")
                .file(new MockMultipartFile("request", "request.json", MediaType.APPLICATION_JSON_VALUE,
                        requestJson.getBytes(StandardCharsets.UTF_8)));
        if (profilePhoto != null) request.file(profilePhoto);
        if (governmentDocument != null) request.file(governmentDocument);
        if (businessDocument != null) request.file(businessDocument);
        return mockMvc.perform(request);
    }

    private String validRequest(String email, String proof, String identityReference) {
        return "{\"personal\":{\"fullName\":\"Test Provider\",\"mobileNumber\":\"9876543210\",\"email\":\"" + email
                + "\"},\"business\":{\"businessName\":\"Test Home Services\",\"businessType\":\"Individual\","
                + "\"businessDescription\":\"Qualified home service provider\",\"yearsOfExperience\":4},"
                + "\"address\":{\"houseBuildingNumber\":\"12\",\"streetArea\":\"Central Area\",\"city\":\"Test City\","
                + "\"state\":\"Test State\",\"pinCode\":\"12345\",\"governmentIdType\":\"Aadhaar\","
                + "\"governmentIdNumber\":\"123456789012\"},\"service\":{\"serviceCategory\":\"Repair\","
                + "\"specificServicesOffered\":\"Home repairs\",\"serviceDescription\":\"Reliable home repairs\","
                + "\"serviceLocation\":\"Test City\",\"serviceCoverageArea\":\"Nearby areas\",\"startingPrice\":75.00,"
                + "\"workingDays\":\"Weekdays\",\"workingHours\":\"09:00-17:00\",\"homeServiceAvailable\":true},"
                + "\"identity\":{\"aadhaarVerificationReference\":\"" + identityReference + "\"},"
                + "\"terms\":{\"accepted\":true,\"termsVersion\":\"1.0\"},\"password\":\"" + PASSWORD
                + "\",\"confirmPassword\":\"" + PASSWORD + "\",\"registrationVerificationToken\":\"" + proof
                + "\",\"userId\":999,\"role\":\"ADMIN\"}";
    }

    private String verifiedProof(String email) throws Exception {
        AtomicReference<String> deliveredOtp = new AtomicReference<>();
        doAnswer(invocation -> {
            deliveredOtp.set(invocation.getArgument(1, String.class));
            return null;
        }).when(emailService).sendRegistrationOtp(eq(email), anyString());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());
        JsonNode verified = objectMapper.readTree(mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/verify-otp")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"" + email + "\",\"otp\":\"" + deliveredOtp.get() + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        return verified.path("data").path("registrationVerificationToken").asText();
    }

    private String verifiedIdentity(String email) {
        String reference = "identity-" + UUID.randomUUID();
        IdentityVerificationRecord record = new IdentityVerificationRecord();
        record.setEmail(email);
        record.setVerificationReference(reference);
        record.setStatus(IdentityVerificationStatus.VERIFIED);
        record.setVerifiedAt(LocalDateTime.now(ZoneOffset.UTC));
        record.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(10));
        identityRecords.saveAndFlush(record);
        return reference;
    }

    private void seedProof(String email, String proof, LocalDateTime expiresAt) {
        EmailVerificationRecord record = new EmailVerificationRecord();
        record.setEmail(email);
        record.setTokenHash(SecureHashUtil.sha256(proof));
        record.setExpiresAt(expiresAt);
        record.setRevoked(false);
        record.setAttempts(0);
        emailVerificationRecords.saveAndFlush(record);
    }

    private MockMultipartFile png(String filename, byte[] bytes) {
        return new MockMultipartFile("profilePhoto", filename, MediaType.IMAGE_PNG_VALUE, bytes);
    }

    private MockMultipartFile pdf(String partName, byte[] bytes) {
        return new MockMultipartFile("governmentIdDocument", partName, MediaType.APPLICATION_PDF_VALUE, bytes);
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.test";
    }

    private Counts counts() {
        return new Counts(users.count(), profiles.count(), services.count(), documents.count(), termsAcceptances.count());
    }

    private void assertCountsUnchanged(Counts before) {
        assertEquals(before, counts());
    }

    private void createExistingProvider(String email) {
        Role role = roles.findByName(RoleName.SERVICE_PROVIDER).orElseThrow();
        User user = new User();
        user.setFullName("Existing Provider");
        user.setEmail(email);
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setIsActive(true);
        users.saveAndFlush(user);
    }

    private static byte[] createPng() {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png", output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private record Counts(long users, long profiles, long services, long documents, long terms) { }
}