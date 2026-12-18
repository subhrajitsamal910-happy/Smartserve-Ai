package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.smartserve.entity.CustomerProfile;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.CustomerProfileRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-profile-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "smartserve.storage.local-root=target/test-profile-uploads"
})
@AutoConfigureMockMvc
class CustomerProfileIntegrationTest {
    private static final byte[] PNG_CONTENT = createPng();

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private CustomerProfileRepository profileRepository;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private String email;
    private String accessToken;
    private User customer;
    private CustomerProfile profile;

    @BeforeEach
    void createCustomerAndLogin() throws Exception {
        email = "profile-" + UUID.randomUUID() + "@example.com";
        customer = createUser(email, RoleName.USER);
        profile = new CustomerProfile();
        profile.setUser(customer);
        profile.setAddress("Existing address remains untouched");
        profile.setAlternateMobileNumber("1234567890");
        profile = profileRepository.saveAndFlush(profile);
        accessToken = login(email);
    }

    @Test
    void customerCanViewAndUpdateOwnProfileWithoutChangingAccountSecurityFields() throws Exception {
        mockMvc.perform(get("/api/customer/profile").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.firstName").value("Profile"))
                .andExpect(jsonPath("$.data.lastName").value("Customer"))
                .andExpect(jsonPath("$.data.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        String update = "{\"firstName\":\"Ava\",\"lastName\":\"Example\",\"phoneNumber\":\"9876543210\","
                + "\"gender\":\"FEMALE\",\"dateOfBirth\":\"1998-04-03\",\"email\":\"attacker@example.com\","
                + "\"role\":\"ADMIN\",\"isActive\":false}";
        mockMvc.perform(put("/api/customer/profile").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Ava"))
                .andExpect(jsonPath("$.data.lastName").value("Example"))
                .andExpect(jsonPath("$.data.gender").value("FEMALE"));

        User reloaded = userRepository.findById(customer.getId()).orElseThrow();
        CustomerProfile reloadedProfile = profileRepository.findByUserId(customer.getId()).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(email, reloaded.getEmail());
        org.junit.jupiter.api.Assertions.assertEquals(roleRepository.findByName(RoleName.USER).orElseThrow().getId(),
                reloaded.getRole().getId());
        org.junit.jupiter.api.Assertions.assertTrue(reloaded.getIsActive());
        org.junit.jupiter.api.Assertions.assertEquals("Ava Example", reloaded.getFullName());
        org.junit.jupiter.api.Assertions.assertEquals("Existing address remains untouched", reloadedProfile.getAddress());
        assertTrue(reloadedProfile.getUpdatedAt().isAfter(reloadedProfile.getCreatedAt()));
    }

    @Test
    void profileEndpointEnforcesAuthenticationAndCustomerRole() throws Exception {
        mockMvc.perform(get("/api/customer/profile")).andExpect(status().isUnauthorized());

        String providerEmail = "provider-" + UUID.randomUUID() + "@example.com";
        createUser(providerEmail, RoleName.SERVICE_PROVIDER);
        String providerToken = login(providerEmail);
        mockMvc.perform(get("/api/customer/profile").header("Authorization", "Bearer " + providerToken))
                .andExpect(status().isForbidden());

        String adminEmail = "admin-" + UUID.randomUUID() + "@example.com";
        createUser(adminEmail, RoleName.ADMIN);
        String adminToken = login(adminEmail);
        mockMvc.perform(get("/api/customer/profile").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void profileValidationAndPhotoUploadReplaceGetAndDeleteWork() throws Exception {
        String invalidPhone = "{\"firstName\":\"Ava\",\"lastName\":\"Example\",\"phoneNumber\":\"abc\","
                + "\"gender\":\"FEMALE\",\"dateOfBirth\":\"1998-04-03\"}";
        mockMvc.perform(put("/api/customer/profile").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(invalidPhone))
                .andExpect(status().isBadRequest());

        String futureBirth = "{\"firstName\":\"Ava\",\"lastName\":\"Example\",\"phoneNumber\":\"9876543210\","
                + "\"gender\":\"FEMALE\",\"dateOfBirth\":\"2999-01-01\"}";
        mockMvc.perform(put("/api/customer/profile").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(futureBirth))
                .andExpect(status().isBadRequest());

        MockMultipartFile first = png("first.png");
        mockMvc.perform(multipart("/api/customer/profile/photo").file(first)
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profilePhotoUrl").value("/api/customer/profile/photo"))
                .andReturn();
        String oldReference = profileRepository.findByUserId(customer.getId()).orElseThrow().getProfilePhotoReference();
        assertTrue(Files.exists(Path.of("target/test-profile-uploads").resolve(oldReference)));

        MockMultipartFile replacement = png("replacement.png");
        mockMvc.perform(multipart("/api/customer/profile/photo").file(replacement)
                        .with(request -> { request.setMethod("PUT"); return request; })
                        .header("Authorization", bearer()))
                .andExpect(status().isOk());
        String newReference = profileRepository.findByUserId(customer.getId()).orElseThrow().getProfilePhotoReference();
        assertNotEquals(oldReference, newReference);
        assertTrue(Files.notExists(Path.of("target/test-profile-uploads").resolve(oldReference)));

        mockMvc.perform(get("/api/customer/profile/photo").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));

        mockMvc.perform(multipart("/api/customer/profile/photo").file(
                        new MockMultipartFile("photo", "empty.png", "image/png", new byte[0]))
                        .header("Authorization", bearer()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/customer/profile/photo").file(
                        new MockMultipartFile("photo", "bad.gif", "image/gif", PNG_CONTENT))
                        .header("Authorization", bearer()))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(multipart("/api/customer/profile/photo").file(
                        new MockMultipartFile("photo", "broken.png", "image/png", new byte[] {1, 2, 3}))
                        .header("Authorization", bearer()))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(multipart("/api/customer/profile/photo").file(
                        new MockMultipartFile("photo", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1]))
                        .header("Authorization", bearer()))
                .andExpect(status().isPayloadTooLarge());

        mockMvc.perform(delete("/api/customer/profile/photo").header("Authorization", bearer()))
                .andExpect(status().isOk());
        assertNull(profileRepository.findByUserId(customer.getId()).orElseThrow().getProfilePhotoReference());
        mockMvc.perform(get("/api/customer/profile/photo").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
    }

    private MockMultipartFile png(String filename) {
        return new MockMultipartFile("photo", filename, "image/png", PNG_CONTENT);
    }

    private static byte[] createPng() {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png", output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private String bearer() {
        return "Bearer " + accessToken;
    }

    private String login(String loginEmail) throws Exception {
        String body = "{\"email\":\"" + loginEmail + "\",\"password\":\"Customer@123\"}";
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String marker = "\"accessToken\":\"";
        int start = response.indexOf(marker);
        if (start < 0) throw new IllegalStateException("Login response did not contain an access token.");
        start += marker.length();
        int end = response.indexOf('"', start);
        if (end < 0) throw new IllegalStateException("Login response contained an invalid access token.");
        return response.substring(start, end);
    }

    private User createUser(String userEmail, RoleName roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = new User();
        user.setFullName("Profile Customer");
        user.setEmail(userEmail);
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode("Customer@123"));
        user.setIsActive(true);
        user.setRole(role);
        return userRepository.saveAndFlush(user);
    }
}
