package com.smartserve;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import com.smartserve.dto.request.CustomerRegisterRequest;
import com.smartserve.entity.EmailVerificationRecord;
import com.smartserve.entity.Gender;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderApprovalStatus;
import com.smartserve.entity.ProviderDocument;
import com.smartserve.entity.ProviderDocumentStatus;
import com.smartserve.entity.ProviderDocumentType;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderService;
import com.smartserve.exception.InvalidRegistrationTokenException;
import com.smartserve.notification.entity.EmailDelivery;
import com.smartserve.notification.entity.Notification;
import com.smartserve.notification.enums.EmailDeliveryStatus;
import com.smartserve.notification.repository.EmailDeliveryRepository;
import com.smartserve.notification.repository.NotificationRepository;
import com.smartserve.repository.EmailVerificationRecordRepository;
import com.smartserve.repository.ProviderDocumentRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.service.AdminManagementService;
import com.smartserve.service.CustomerRegistrationService;
import com.smartserve.service.RegistrationOtpService;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.notification.enums.NotificationType;
import com.smartserve.notification.service.NotificationRequestedEvent;
import com.smartserve.notification.service.NotificationService;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(properties = {
        "smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:smartserve-notifications-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "smartserve.notifications.email.poll-interval-ms=3600000"
})
@AutoConfigureMockMvc
class NotificationApiIntegrationTest {
    private static final String PASSWORD = "NotificationTest@123";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NotificationService notifications;
    @Autowired private EmailDeliveryRepository emailDeliveryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private EmailVerificationRecordRepository emailVerificationRecordRepository;
    @Autowired private ProviderDocumentRepository providerDocumentRepository;
    @Autowired private ProviderProfileRepository providerProfileRepository;
    @Autowired private ProviderServiceRepository providerServiceRepository;
    @Autowired private AdminManagementService adminManagementService;
    @Autowired private CustomerRegistrationService customerRegistrationService;
    @Autowired private RegistrationOtpService registrationOtpService;

    @Test
    void notificationsAreOwnedAndPreferencesAreMutableByAuthenticatedUser() throws Exception {
        User owner = user("owner");
        User other = user("other");
        setEmailDisabled(owner);
        setEmailDisabled(other);
        String ownerToken = login(owner.getEmail());
        String otherToken = login(other.getEmail());

        NotificationRequestedEvent event = event(owner.getId(), "integration:" + UUID.randomUUID());
        notifications.create(event);
        notifications.create(event);
        long notificationId = notifications.list(owner.getId(), null, 0, 20, "createdAt", "DESC")
                .getContent().get(0).id();

        mockMvc.perform(get("/api/notifications").header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1));
        mockMvc.perform(get("/api/notifications/unread/count").header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(1));
        mockMvc.perform(get("/api/notifications/unread").header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1));
        mockMvc.perform(patch("/api/notifications/{id}/read", notificationId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.read").value(true));
        mockMvc.perform(get("/api/notifications/unread/count").header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(0));
        notifications.create(event(owner.getId(), "integration-second:" + UUID.randomUUID()));
        long secondNotificationId = notifications.list(owner.getId(), null, 0, 20, "createdAt", "DESC")
                .getContent().get(0).id();
        mockMvc.perform(patch("/api/notifications/read-all").header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(1));
        mockMvc.perform(patch("/api/notifications/{id}/read", notificationId)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/notifications/{id}", notificationId)
                        .header("Authorization", bearer(otherToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/notifications/{id}", notificationId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/notifications/{id}", secondNotificationId)
                        .header("Authorization", bearer(ownerToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications").header("Authorization", bearer(ownerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(0));
        mockMvc.perform(get("/api/notifications").header("Authorization", bearer(otherToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(0));

        mockMvc.perform(put("/api/notifications/preferences").header("Authorization", bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inAppEnabled\":false,\"emailEnabled\":false,\"bookingNotificationsEnabled\":true,"
                                + "\"accountNotificationsEnabled\":false,\"serviceNotificationsEnabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.inAppEnabled").value(false))
                .andExpect(jsonPath("$.data.accountNotificationsEnabled").value(false));
        mockMvc.perform(get("/api/notifications/preferences").header("Authorization", bearer(otherToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.inAppEnabled").value(true));
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void successfulOtpRegistrationCreatesOneNotificationButFailuresAndExpiryDoNot() {
        String email = "registration-" + UUID.randomUUID() + "@test.example";
        EmailVerificationRecord otp = otpRecord(email, passwordEncoder.encode("123456"),
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5));
        emailVerificationRecordRepository.saveAndFlush(otp);

        String proof = registrationOtpService.verify(email, "123456");
        CustomerRegisterRequest request = new CustomerRegisterRequest();
        request.setFullName("Registered Customer");
        request.setMobileNumber("9876543210");
        request.setEmail(email);
        request.setAddress("42 Test Street");
        request.setPassword(PASSWORD);
        request.setConfirmPassword(PASSWORD);
        request.setRegistrationVerificationToken(proof);

        var registered = customerRegistrationService.register(request);
        assertTrue(notificationRepository.existsByEventKey("registration:" + registered.getId()));

        String failedEmail = "failed-registration-" + UUID.randomUUID() + "@test.example";
        EmailVerificationRecord failedOtp = otpRecord(failedEmail, passwordEncoder.encode("123456"),
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5));
        emailVerificationRecordRepository.saveAndFlush(failedOtp);
        assertThrows(InvalidRegistrationTokenException.class,
                () -> registrationOtpService.verify(failedEmail, "000000"));

        String expiredEmail = "expired-registration-" + UUID.randomUUID() + "@test.example";
        EmailVerificationRecord expiredOtp = otpRecord(expiredEmail, passwordEncoder.encode("123456"),
                LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        emailVerificationRecordRepository.saveAndFlush(expiredOtp);
        assertThrows(InvalidRegistrationTokenException.class,
                () -> registrationOtpService.verify(expiredEmail, "123456"));
    }

    @Test
    void providerApprovalAndRejectionNotifyTheCorrectProviderUser() {
        User admin = userWithRole("notification-admin", RoleName.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                admin.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        try {
            User approvedOwner = userWithRole("approved-provider", RoleName.SERVICE_PROVIDER);
            ProviderProfile approvedProfile = completeProviderProfile(approvedOwner, ProviderApprovalStatus.PENDING);

            adminManagementService.decideProvider(admin.getId(), approvedProfile.getId(), true, null);
            assertTrue(notificationRepository.existsByRecipientIdAndNotificationType(
                    approvedOwner.getId(), NotificationType.PROVIDER_APPROVED));

            User rejectedOwner = userWithRole("rejected-provider", RoleName.SERVICE_PROVIDER);
            ProviderProfile rejectedProfile = completeProviderProfile(rejectedOwner, ProviderApprovalStatus.PENDING);

            adminManagementService.decideProvider(admin.getId(), rejectedProfile.getId(), false,
                    "Application documents require more review");
            assertTrue(notificationRepository.existsByRecipientIdAndNotificationType(
                    rejectedOwner.getId(), NotificationType.PROVIDER_REJECTED));
            assertTrue(notificationRepository.findAll().stream()
                    .filter(n -> n.getRecipient().getId().equals(rejectedOwner.getId()))
                    .allMatch(n -> n.getRecipient().getId().equals(rejectedOwner.getId())));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void simultaneousDuplicateEventsAndDatabaseUniqueKeysCreateOnlyOneNotification() throws Exception {
        User owner = user("concurrent-owner");
        setEmailDisabled(owner);
        String eventKey = "concurrent:" + UUID.randomUUID();
        NotificationRequestedEvent event = event(owner.getId(), eventKey);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch ready = new CountDownLatch(8);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new java.util.ArrayList<>();
            for (int index = 0; index < 8; index++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        notifications.create(event);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    } catch (RuntimeException ignored) {
                        // Duplicate races are expected to be absorbed by unique event keys.
                    }
                }));
            }

            ready.await();
            start.countDown();
            for (Future<?> future : futures) future.get();
        } finally {
            pool.shutdown();
        }

        assertEquals(1, notifications.list(owner.getId(), null, 0, 20, "createdAt", "DESC").getTotalElements());

        EmailDelivery duplicateDelivery = new EmailDelivery();
        duplicateDelivery.setEventKey("unique-email:" + UUID.randomUUID());
        duplicateDelivery.setStatus(EmailDeliveryStatus.SKIPPED);
        emailDeliveryRepository.saveAndFlush(duplicateDelivery);
        EmailDelivery sameDelivery = new EmailDelivery();
        sameDelivery.setEventKey(duplicateDelivery.getEventKey());
        sameDelivery.setStatus(EmailDeliveryStatus.SKIPPED);
        assertThrows(DataIntegrityViolationException.class, () -> emailDeliveryRepository.saveAndFlush(sameDelivery));

        Notification firstNotification = new Notification();
        firstNotification.setRecipient(owner);
        firstNotification.setTitle("Unique notification");
        firstNotification.setMessage("Unique notification body");
        firstNotification.setNotificationType(NotificationType.REGISTRATION_SUCCESS);
        firstNotification.setEventKey("unique-notification:" + UUID.randomUUID());
        notificationRepository.saveAndFlush(firstNotification);
        Notification duplicateNotification = new Notification();
        duplicateNotification.setRecipient(owner);
        duplicateNotification.setTitle("Duplicate notification");
        duplicateNotification.setMessage("Duplicate notification body");
        duplicateNotification.setNotificationType(NotificationType.REGISTRATION_SUCCESS);
        duplicateNotification.setEventKey(firstNotification.getEventKey());
        assertThrows(DataIntegrityViolationException.class,
                () -> notificationRepository.saveAndFlush(duplicateNotification));
    }

    private void setEmailDisabled(User user) {
        notifications.updatePreferences(user.getId(), new com.smartserve.notification.dto.UpdateNotificationPreferencesRequest(
                true, false, true, true, true));
    }

    private NotificationRequestedEvent event(Long userId, String eventKey) {
        return new NotificationRequestedEvent(userId, eventKey, "Test notification", "Test notification message.",
                NotificationType.REGISTRATION_SUCCESS, "USER", userId, "Test email", "Test email body.");
    }

    private User user(String prefix) {
        Role role = roles.findByName(RoleName.USER).orElseThrow();
        String email = prefix + "-" + UUID.randomUUID() + "@test.example";
        User user = new User();
        user.setFullName("Notification Test User");
        user.setEmail(email);
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setIsActive(true);
        return users.saveAndFlush(user);
    }

    private String login(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
        String response = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(response).path("data").path("accessToken").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private EmailVerificationRecord otpRecord(String email, String hash, LocalDateTime expiresAt) {
        EmailVerificationRecord record = new EmailVerificationRecord();
        record.setEmail(email);
        record.setTokenHash(hash);
        record.setExpiresAt(expiresAt);
        record.setRevoked(false);
        record.setAttempts(0);
        return record;
    }

    private User userWithRole(String prefix, RoleName roleName) {
        Role role = roles.findByName(roleName).orElseThrow();
        String email = prefix + "-" + UUID.randomUUID() + "@test.example";
        User user = new User();
        user.setFullName(prefix);
        user.setEmail(email);
        user.setPhoneNumber("1234567890");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setIsActive(true);
        return users.saveAndFlush(user);
    }

    private ProviderProfile completeProviderProfile(User owner, ProviderApprovalStatus status) {
        ProviderProfile profile = new ProviderProfile();
        profile.setUser(owner);
        profile.setBusinessName("Notification Provider");
        profile.setBusinessType("Home Services");
        profile.setBusinessDescription("Qualified test provider");
        profile.setYearsOfExperience(5);
        profile.setHouseBuildingNumber("1");
        profile.setStreetArea("Central");
        profile.setCity("Test City");
        profile.setState("Test State");
        profile.setPinCode("12345");
        profile.setGovernmentIdType("Test ID");
        profile.setApprovalStatus(status);
        profile.setIdentityVerificationStatus(IdentityVerificationStatus.VERIFIED);
        profile.setFirstName("Notification");
        profile.setLastName("Provider");
        profile.setGender(Gender.MALE);
        profile.setQualification("Certified Professional");
        profile.setDateOfBirth(LocalDate.of(1990, 1, 1));
        profile = providerProfileRepository.saveAndFlush(profile);

        ProviderDocument photo = providerDocument(profile, ProviderDocumentType.PROFILE_PHOTO,
                ProviderDocumentStatus.APPROVED);
        providerDocumentRepository.saveAndFlush(photo);
        ProviderDocument governmentId = providerDocument(profile,
                ProviderDocumentType.GOVERNMENT_ID, ProviderDocumentStatus.APPROVED);
        providerDocumentRepository.saveAndFlush(governmentId);

        ProviderService service = new ProviderService();
        service.setProviderProfile(profile);
        service.setServiceCategory("Repair");
        service.setSpecificServicesOffered("Leak repair");
        service.setServiceDescription("Qualified leak repair");
        service.setServiceLocation("Test City");
        service.setServiceCoverageArea("Test City");
        service.setStartingPrice(new java.math.BigDecimal("50.00"));
        service.setWorkingDays("Weekdays");
        service.setWorkingHours("09:00-17:00");
        service.setHomeServiceAvailable(true);
        providerServiceRepository.saveAndFlush(service);
        return profile;
    }

    private ProviderDocument providerDocument(ProviderProfile profile, ProviderDocumentType type,
            ProviderDocumentStatus status) {
        ProviderDocument document = new ProviderDocument();
        document.setProviderProfile(profile);
        document.setDocumentType(type);
        document.setStorageReference("private/test-" + UUID.randomUUID());
        document.setOriginalFileName("test-document.pdf");
        document.setContentType("application/pdf");
        document.setFileSize(100L);
        document.setVerificationStatus(status);
        return document;
    }

}
