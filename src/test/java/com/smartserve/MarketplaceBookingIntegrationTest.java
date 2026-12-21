package com.smartserve;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import com.smartserve.entity.CustomerProfile;
import com.smartserve.entity.ProviderApprovalStatus;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.CustomerProfileRepository;
import com.smartserve.notification.repository.NotificationRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-marketplace-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class MarketplaceBookingIntegrationTest {
    private static final String PASSWORD = "MarketplaceTest@123";
    private final ObjectMapper mapper = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private CustomerProfileRepository customerProfiles;
    @Autowired private ProviderProfileRepository providerProfiles;
    @Autowired private NotificationRepository notifications;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void categoryDiscoveryProviderListingBookingLifecycleAndOwnershipAreEnforced() throws Exception {
        String suffix = UUID.randomUUID().toString();
        User admin = user("admin-" + suffix + "@test.example", RoleName.ADMIN);
        User provider = user("provider-" + suffix + "@test.example", RoleName.SERVICE_PROVIDER);
        User otherProvider = user("other-provider-" + suffix + "@test.example", RoleName.SERVICE_PROVIDER);
        User customer = user("customer-" + suffix + "@test.example", RoleName.USER);
        User otherCustomer = user("other-" + suffix + "@test.example", RoleName.USER);
        ProviderProfile providerProfile = providerProfile(provider);
        ProviderProfile pendingProvider = providerProfile(otherProvider);
        pendingProvider.setApprovalStatus(ProviderApprovalStatus.PENDING);
        providerProfiles.saveAndFlush(pendingProvider);
        customerProfile(customer);
        customerProfile(otherCustomer);
        String adminToken = login(admin.getEmail());
        String providerToken = login(provider.getEmail());
        String otherProviderToken = login(otherProvider.getEmail());
        String customerToken = login(customer.getEmail());
        String otherToken = login(otherCustomer.getEmail());

        MvcResult categoryResult = mockMvc.perform(post("/api/admin/service-categories")
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Plumbing\",\"description\":\"Home plumbing repairs\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.active").value(true)).andReturn();
        long categoryId = read(categoryResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/admin/service-categories").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"pLuMbInG\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/admin/service-categories").header("Authorization", bearer(customerToken)))
                .andExpect(status().isForbidden());

        String listing = serviceJson(categoryId, "75.00");
        mockMvc.perform(post("/api/provider/services").header("Authorization", bearer(providerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(serviceJson(categoryId, "-1.00")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/provider/services").header("Authorization", bearer(otherProviderToken))
                        .contentType(MediaType.APPLICATION_JSON).content(serviceJson(categoryId, "75.00")))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/provider/services").header("Authorization", bearer(customerToken)))
                .andExpect(status().isForbidden());
        MvcResult serviceResult = mockMvc.perform(post("/api/provider/services")
                        .header("Authorization", bearer(providerToken)).contentType(MediaType.APPLICATION_JSON).content(listing))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.basePrice").value(75.0)).andReturn();
        long serviceId = read(serviceResult).path("data").path("id").asLong();
        mockMvc.perform(get("/api/customer/services/search").param("query", "leak")
                        .header("Authorization", bearer(customerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1));

        LocalDate date = LocalDate.now().plusDays(2);
        String bookingRequest = "{\"serviceId\":" + serviceId + ",\"preferredBookingDate\":\"" + date
                + "\",\"preferredStartTime\":\"10:00:00\",\"preferredEndTime\":\"11:00:00\","
                + "\"serviceAddress\":\"42 Main Street\",\"customerNotes\":\"Please call on arrival\"}";
        MvcResult bookingResult = mockMvc.perform(post("/api/customer/bookings")
                        .header("Authorization", bearer(customerToken)).contentType(MediaType.APPLICATION_JSON).content(bookingRequest))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.bookingPrice").value(75.0)).andReturn();
        long bookingId = read(bookingResult).path("data").path("id").asLong();
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByEventKey("booking:" + bookingId + ":booking_created"));
        mockMvc.perform(get("/api/customer/bookings/{id}", bookingId).header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound());

        String overlapRequest = bookingRequest.replace("\"serviceAddress\":\"42 Main Street\"", "\"serviceAddress\":\"99 Other Street\"");
        MvcResult overlapResult = mockMvc.perform(post("/api/customer/bookings")
                        .header("Authorization", bearer(otherToken)).contentType(MediaType.APPLICATION_JSON).content(overlapRequest))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("PENDING")).andReturn();
        long overlapId = read(overlapResult).path("data").path("id").asLong();

        mockMvc.perform(put("/api/provider/services/{id}", serviceId).header("Authorization", bearer(providerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(serviceJson(categoryId, "125.00")))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/provider/bookings/{id}/accept", bookingId)
                        .header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.bookingPrice").value(75.0));
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByEventKey("booking:" + bookingId + ":booking_accepted"));
        mockMvc.perform(patch("/api/provider/bookings/{id}/accept", overlapId)
                        .header("Authorization", bearer(providerToken)))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/provider/bookings/{id}", bookingId).header("Authorization", bearer(otherProviderToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/provider/bookings/{id}/confirm", bookingId).header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        mockMvc.perform(patch("/api/provider/bookings/{id}/start", bookingId).header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByEventKey("booking:" + bookingId + ":service_started"));
        mockMvc.perform(patch("/api/provider/bookings/{id}/complete", bookingId).header("Authorization", bearer(providerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByEventKey("booking:" + bookingId + ":service_completed"));
        mockMvc.perform(patch("/api/customer/bookings/{id}/cancel", bookingId)
                        .header("Authorization", bearer(customerToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No longer required\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/customer/bookings/{id}/history", bookingId).header("Authorization", bearer(customerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(5));
        mockMvc.perform(patch("/api/customer/bookings/{id}/cancel", overlapId)
                        .header("Authorization", bearer(otherToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Customer plans changed\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByEventKey("booking:" + overlapId + ":booking_cancelled"));
        mockMvc.perform(get("/api/admin/bookings/{id}", bookingId).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        mockMvc.perform(get("/api/admin/bookings/statistics").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.COMPLETED").value(1));

        mockMvc.perform(get("/api/provider/bookings/{id}", bookingId).header("Authorization", bearer(otherToken)))
                .andExpect(status().isForbidden());
        org.junit.jupiter.api.Assertions.assertEquals(ProviderApprovalStatus.APPROVED, providerProfile.getApprovalStatus());
        org.junit.jupiter.api.Assertions.assertEquals(0, new BigDecimal("125.00").compareTo(
                new BigDecimal(read(mockMvc.perform(get("/api/provider/services/{id}", serviceId)
                        .header("Authorization", bearer(providerToken))).andReturn()).path("data").path("basePrice").asText())));
        mockMvc.perform(patch("/api/admin/service-categories/{id}/deactivate", categoryId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/customer/services/search").param("query", "leak")
                        .header("Authorization", bearer(customerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(0));

        mockMvc.perform(patch("/api/admin/providers/{id}/reject", pendingProvider.getId())
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Application review incomplete\"}"))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByRecipientIdAndNotificationType(
                otherProvider.getId(), com.smartserve.notification.enums.NotificationType.PROVIDER_REJECTED));
        mockMvc.perform(patch("/api/admin/providers/{id}/suspend", providerProfile.getId())
                        .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Temporary policy review\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/admin/providers/{id}/activate", providerProfile.getId())
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByRecipientIdAndNotificationType(
                provider.getId(), com.smartserve.notification.enums.NotificationType.ACCOUNT_SUSPENDED));
        org.junit.jupiter.api.Assertions.assertTrue(notifications.existsByRecipientIdAndNotificationType(
                provider.getId(), com.smartserve.notification.enums.NotificationType.ACCOUNT_REACTIVATED));
    }

    private User user(String email, RoleName roleName) {
        Role role = roles.findByName(roleName).orElseThrow();
        User user = new User();
        user.setFullName("Marketplace Test User");
        user.setEmail(email);
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setIsActive(true);
        return users.saveAndFlush(user);
    }

    private ProviderProfile providerProfile(User user) {
        ProviderProfile profile = new ProviderProfile();
        profile.setUser(user);
        profile.setBusinessName("Test Plumbing");
        profile.setBusinessType("Home services");
        profile.setBusinessDescription("Qualified plumbing provider");
        profile.setYearsOfExperience(5);
        profile.setHouseBuildingNumber("1");
        profile.setStreetArea("Central");
        profile.setCity("Test City");
        profile.setState("Test State");
        profile.setPinCode("12345");
        profile.setGovernmentIdType("Test ID");
        profile.setApprovalStatus(ProviderApprovalStatus.APPROVED);
        profile.setIdentityVerificationStatus(com.smartserve.entity.IdentityVerificationStatus.VERIFIED);
        return providerProfiles.saveAndFlush(profile);
    }

    private void customerProfile(User user) {
        CustomerProfile profile = new CustomerProfile();
        profile.setUser(user);
        profile.setAddress("42 Main Street");
        customerProfiles.saveAndFlush(profile);
    }

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).path("data").path("accessToken").asText();
    }

    private String serviceJson(long categoryId, String price) {
        return "{\"categoryId\":" + categoryId + ",\"serviceName\":\"Leak repair\","
                + "\"description\":\"Residential leak repairs\",\"basePrice\":" + price + ","
                + "\"pricingType\":\"FIXED\",\"estimatedDurationMinutes\":60,"
                + "\"serviceLocation\":\"Test City\",\"serviceCoverageArea\":\"Test City\","
                + "\"workingDays\":\"Weekdays\",\"workingHours\":\"09:00-17:00\","
                + "\"homeServiceAvailable\":true}";
    }

    private JsonNode read(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
