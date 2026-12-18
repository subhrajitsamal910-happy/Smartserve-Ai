package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartserve.entity.Gender;
import com.smartserve.entity.ProviderDocument;
import com.smartserve.entity.ProviderDocumentType;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderService;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.ProviderDocumentRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-provider-profile-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class ProviderProfileIntegrationTest {
    private static final Path STORAGE_ROOT = Path.of(System.getProperty("java.io.tmpdir"),
            "smartserve-provider-profile-test-" + UUID.randomUUID());

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("smartserve.storage.local-root", () -> STORAGE_ROOT.toString());
    }

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private ProviderProfileRepository profileRepository;
    @Autowired private ProviderServiceRepository providerServiceRepository;
    @Autowired private ProviderDocumentRepository documentRepository;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private User provider;
    private ProviderProfile profile;
    private String providerToken;
    private String customerToken;
    private String adminToken;

    @BeforeEach
    void createIsolatedUsersAndProvider() throws Exception {
        String suffix = UUID.randomUUID().toString();
        provider = createUser("provider-" + suffix + "@example.test", RoleName.SERVICE_PROVIDER);
        profile = createProviderProfile(provider);
        User otherProvider = createUser("other-provider-" + suffix + "@example.test", RoleName.SERVICE_PROVIDER);
        createProviderProfile(otherProvider);
        customerToken = login(createUser("customer-" + suffix + "@example.test", RoleName.USER));
        providerToken = login(provider);
        adminToken = login(createUser("admin-" + suffix + "@example.test", RoleName.ADMIN));
    }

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
    void profileReadUpdateValidationAndRoleBoundariesWork() throws Exception {
        mockMvc.perform(get("/api/provider/profile").header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(provider.getEmail()))
                .andExpect(jsonPath("$.data.professionalBio").value("Existing provider bio"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        String update = "{\"firstName\":\"Ava\",\"lastName\":\"Provider\",\"phoneNumber\":\"9876543210\","
                + "\"gender\":\"FEMALE\",\"dateOfBirth\":\"1990-01-02\",\"professionalBio\":null,"
                + "\"experienceYears\":8,\"skills\":[\"Plumbing\"],\"qualification\":null,"
                + "\"state\":\"New State\",\"city\":\"New City\",\"area\":\"New Area\",\"postalCode\":\"54321\","
                + "\"role\":\"ADMIN\",\"approvalStatus\":\"APPROVED\",\"verificationStatus\":\"VERIFIED\"}";
        mockMvc.perform(put("/api/provider/profile").header("Authorization", bearer(providerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.professionalBio").value("Existing provider bio"))
                .andExpect(jsonPath("$.data.qualification").value("Existing qualification"))
                .andExpect(jsonPath("$.data.approvalStatus").value("PENDING"));

        User reloaded = userRepository.findById(provider.getId()).orElseThrow();
        assertTrue(reloaded.getRole().getId().equals(
                roleRepository.findByName(RoleName.SERVICE_PROVIDER).orElseThrow().getId()));
        assertTrue(profileRepository.findByUserId(provider.getId()).orElseThrow().getBusinessDescription()
                .equals("Existing provider bio"));

        mockMvc.perform(put("/api/provider/profile").header("Authorization", bearer(providerToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/provider/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/provider/profile").header("Authorization", bearer(customerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/provider-documents/pending").header("Authorization", bearer(providerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/provider-documents/1/approve").header("Authorization", bearer(providerToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void photoUploadValidatesBytesAndKeepsPhotoPrivate() throws Exception {
        mockMvc.perform(multipart("/api/provider/profile/photo").file(png("provider.png"))
                        .header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profilePhotoUrl").value("/api/provider/profile/photo"));
        mockMvc.perform(get("/api/provider/profile/photo").header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG));
        mockMvc.perform(multipart("/api/provider/profile/photo").file(
                        new MockMultipartFile("photo", "bad.png", "image/png", new byte[] {1, 2, 3}))
                        .header("Authorization", bearer(providerToken)))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(delete("/api/provider/profile/photo").header("Authorization", bearer(providerToken)))
                .andExpect(status().isConflict());
    }

    @Test
    void providerDocumentsArePrivateAndAdminsCanReviewWithAuditAndResubmission() throws Exception {
        Long firstId = uploadDocument(ProviderDocumentType.GOVERNMENT_ID, "government.pdf");
        Long businessId = uploadDocument(ProviderDocumentType.BUSINESS_REGISTRATION, "business.pdf");

        mockMvc.perform(get("/api/provider/profile/documents/{id}/file", firstId)
                        .header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF));
        ProviderDocument otherProviderDocument = saveDocumentForOtherProvider();
        mockMvc.perform(get("/api/provider/profile/documents/{id}/file", otherProviderDocument.getId())
                        .header("Authorization", bearer(providerToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/provider-documents/pending").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/provider-documents/{id}", firstId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.providerEmail").value(provider.getEmail()));
        mockMvc.perform(get("/api/admin/provider-documents/{id}/file", firstId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF));

        mockMvc.perform(put("/api/admin/provider-documents/{id}/reject", businessId)
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/provider-documents/{id}/reject", businessId)
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/admin/provider-documents/{id}/reject", businessId)
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Please upload a clearer business certificate.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.data.reviewedByEmail").value("admin-" + extractSuffix(provider.getEmail()) + "@example.test"));

        Long replacementId = uploadDocument(ProviderDocumentType.BUSINESS_REGISTRATION, "business-revised.pdf");
        assertNotEquals(businessId, replacementId);
        mockMvc.perform(get("/api/admin/provider-documents/{id}", replacementId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.replacesDocumentId").value(businessId));

        mockMvc.perform(put("/api/admin/provider-documents/{id}/approve", firstId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.reviewedAt").isNotEmpty());
        mockMvc.perform(put("/api/admin/provider-documents/{id}/reject", firstId)
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Conflicting decision\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/provider/profile/verification-status")
                        .header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.identityStatus").value("VERIFIED"));

        Long laterSubmissionId = uploadDocument(ProviderDocumentType.GOVERNMENT_ID, "government-later.pdf");
        assertNotEquals(firstId, laterSubmissionId);
        assertTrue(documentRepository.findById(firstId).orElseThrow().getVerificationStatus().name().equals("APPROVED"));
        mockMvc.perform(get("/api/provider/profile/documents").header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk());
    }

    private Long uploadDocument(ProviderDocumentType type, String filename) throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/provider/profile/documents")
                        .file(new MockMultipartFile("file", filename, "application/pdf", pdfBytes()))
                        .param("documentType", type.name()).header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return response.path("data").path("id").asLong();
    }

    private ProviderDocument saveDocumentForOtherProvider() {
        User other = userRepository.findAll().stream()
                .filter(user -> user.getEmail().startsWith("other-provider-"))
                .findFirst().orElseThrow();
        ProviderProfile otherProfile = profileRepository.findByUserId(other.getId()).orElseThrow();
        ProviderDocument document = new ProviderDocument();
        document.setProviderProfile(otherProfile);
        document.setDocumentType(ProviderDocumentType.GOVERNMENT_ID);
        document.setStorageReference("missing/private.pdf");
        document.setOriginalFileName("private.pdf");
        document.setContentType("application/pdf");
        document.setFileSize(8L);
        document.setVerificationStatus(com.smartserve.entity.ProviderDocumentStatus.PENDING);
        document.setUploadedAt(java.time.LocalDateTime.now());
        return documentRepository.saveAndFlush(document);
    }

    private User createUser(String email, RoleName roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = new User();
        user.setFullName("Test Provider");
        user.setEmail(email);
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode("TestPassword@123"));
        user.setIsActive(true);
        user.setRole(role);
        return userRepository.saveAndFlush(user);
    }

    private ProviderProfile createProviderProfile(User user) {
        ProviderProfile value = new ProviderProfile();
        value.setUser(user);
        value.setFirstName("Test");
        value.setLastName("Provider");
        value.setGender(Gender.OTHER);
        value.setDateOfBirth(java.time.LocalDate.of(1990, 1, 1));
        value.setBusinessName("Test Provider Business");
        value.setBusinessType("Individual");
        value.setBusinessDescription("Existing provider bio");
        value.setYearsOfExperience(3);
        value.setQualification("Existing qualification");
        value.setHouseBuildingNumber("10");
        value.setStreetArea("Old Area");
        value.setCity("Old City");
        value.setState("Old State");
        value.setPinCode("12345");
        value.setGovernmentIdType("Government ID");
        value.setIdentityVerificationStatus(com.smartserve.entity.IdentityVerificationStatus.PENDING);
        value = profileRepository.saveAndFlush(value);
        ProviderService providerService = new ProviderService();
        providerService.setProviderProfile(value);
        providerService.setServiceCategory("Home Services");
        providerService.setSpecificServicesOffered("Existing skill");
        providerService.setServiceDescription("Home service work");
        providerService.setServiceLocation("Old City");
        providerService.setServiceCoverageArea("Old City");
        providerService.setStartingPrice(java.math.BigDecimal.valueOf(100));
        providerService.setWorkingDays("Weekdays");
        providerService.setWorkingHours("09:00-17:00");
        providerService.setHomeServiceAvailable(true);
        providerServiceRepository.saveAndFlush(providerService);
        return value;
    }

    private String login(User user) throws Exception {
        String json = "{\"email\":\"" + user.getEmail() + "\",\"password\":\"TestPassword@123\"}";
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("accessToken").asText();
    }

    private MockMultipartFile png(String filename) {
        return new MockMultipartFile("photo", filename, "image/png", pngBytes());
    }

    private static byte[] pngBytes() {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png", output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static byte[] pdfBytes() {
        return "%PDF-1.4\n1 0 obj<<>>endobj\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    private String bearer(String token) { return "Bearer " + token; }
    private String extractSuffix(String email) { return email.substring("provider-".length(), email.indexOf('@')); }
}
