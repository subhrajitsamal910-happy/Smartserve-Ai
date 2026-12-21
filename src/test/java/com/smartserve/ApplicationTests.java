package com.smartserve;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.entity.CustomerProfile;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderApprovalStatus;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderDocument;
import com.smartserve.entity.ProviderDocumentStatus;
import com.smartserve.entity.ProviderDocumentType;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.repository.CustomerProfileRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.AdminAuditLogRepository;
import com.smartserve.repository.ProviderDocumentRepository;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"smartserve.jwt.secret=test-only-signing-key-with-at-least-32-bytes",
		"spring.datasource.url=jdbc:h2:mem:smartserve-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
		"spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class ApplicationTests {
	@Autowired
	private MockMvc mockMvc;
	@Autowired private UserRepository userRepository;
	@Autowired private RoleRepository roleRepository;
	@Autowired private PasswordEncoder passwordEncoder;
	@Autowired private CustomerProfileRepository customerProfiles;
	@Autowired private ProviderProfileRepository providerProfiles;
	@Autowired private AdminAuditLogRepository auditLogs;
	@Autowired private ProviderDocumentRepository providerDocuments;

	@Test
	void contextLoads() {
	}

	@Test
	void openApiDocumentationIsPublicAndDeclaresJwtAuthentication() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.info.title").value("Smart Serve AI REST API"))
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
				.andExpect(jsonPath("$.paths['/api/auth/login'].post").exists())
				.andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['423']").exists())
				.andExpect(jsonPath("$.paths['/api/auth/forgot-password'].post").exists())
				.andExpect(jsonPath("$.paths['/api/customer/profile'].get").exists())
				.andExpect(jsonPath("$.paths['/api/customer/profile'].put").exists())
				.andExpect(jsonPath("$.paths['/api/customer/profile/photo'].post").exists())
				.andExpect(jsonPath("$.paths['/api/customer/profile/photo'].delete").exists())
				.andExpect(jsonPath("$.paths['/api/auth/logout'].post.security[0].bearerAuth").exists());
	}

	@Test
	void swaggerUiIsPublicAndBusinessAuthenticationRemainsRequired() throws Exception {
		mockMvc.perform(get("/swagger-ui/index.html"))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/auth/me"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void loginApiPersistsFailuresLocksOnSixthAndRejectsCorrectPasswordWhileLocked() throws Exception {
		String email = "lockout-" + java.util.UUID.randomUUID() + "@example.com";
		User user = createLoginUser(email);
		for (int attempt = 1; attempt <= 5; attempt++) {
			login(email, "WrongPassword@123")
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.data.remainingAttempts").value(6 - attempt));
		}
		login(email, "WrongPassword@123")
				.andExpect(status().isLocked())
				.andExpect(jsonPath("$.data.remainingAttempts").value(0))
				.andExpect(jsonPath("$.data.locked").value(true))
				.andExpect(jsonPath("$.data.remainingLockTime").value(3600));

		User locked = userRepository.findById(user.getId()).orElseThrow();
		org.junit.jupiter.api.Assertions.assertEquals(6, locked.getFailedLoginAttempts());
		org.junit.jupiter.api.Assertions.assertNotNull(locked.getAccountLockedUntil());
		login(email, "CorrectPassword@123").andExpect(status().isLocked());
		org.junit.jupiter.api.Assertions.assertEquals(6,
				userRepository.findById(user.getId()).orElseThrow().getFailedLoginAttempts());
	}

	@Test
	void successfulLoginResetsPersistedFailureCounter() throws Exception {
		String email = "login-reset-" + java.util.UUID.randomUUID() + "@example.com";
		User user = createLoginUser(email);
		login(email, "WrongPassword@123").andExpect(status().isUnauthorized());
		login(email, "WrongPassword@123").andExpect(status().isUnauthorized());

		login(email, "CorrectPassword@123")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.data.sessionExpiresAt").isNotEmpty());

		User authenticated = userRepository.findById(user.getId()).orElseThrow();
		org.junit.jupiter.api.Assertions.assertEquals(0, authenticated.getFailedLoginAttempts());
		org.junit.jupiter.api.Assertions.assertNull(authenticated.getFirstFailedAttemptAt());
		org.junit.jupiter.api.Assertions.assertNull(authenticated.getLastFailedLoginAt());
	}

	@Test
	void adminProfileAndDashboardUseExistingJwtAndRejectCustomerAndAnonymousUsers() throws Exception {
		String adminEmail = "admin-" + java.util.UUID.randomUUID() + "@example.com";
		User admin = createUser(adminEmail, RoleName.ADMIN);
		String adminToken = accessToken(login(adminEmail, "CorrectPassword@123").andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		mockMvc.perform(get("/api/admin/profile").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(admin.getId()))
				.andExpect(jsonPath("$.data.role").value("ADMIN")).andExpect(jsonPath("$.data.password").doesNotExist());
		mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.accounts.totalUsers").value((int) userRepository.count()))
				.andExpect(jsonPath("$.data.accounts.suspendedAccounts").value(userRepository.countByIsActiveFalse()))
				.andExpect(jsonPath("$.data.verification.totalDocuments").isNumber());

		String customerEmail = "customer-" + java.util.UUID.randomUUID() + "@example.com";
		createUser(customerEmail, RoleName.USER);
		String customerToken = accessToken(login(customerEmail, "CorrectPassword@123").andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + customerToken))
				.andExpect(status().isForbidden());
		String providerEmail = "provider-admin-denial-" + java.util.UUID.randomUUID() + "@example.com";
		createUser(providerEmail, RoleName.SERVICE_PROVIDER);
		String providerToken = accessToken(login(providerEmail, "CorrectPassword@123").andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + providerToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
	}

	@Test
	void adminListsPagedProfilesAndSuspendsReactivatesWithAudit() throws Exception {
		String adminEmail = "admin-actions-" + java.util.UUID.randomUUID() + "@example.com";
		User actionAdmin = createUser(adminEmail, RoleName.ADMIN);
		String token = accessToken(login(adminEmail, "CorrectPassword@123").andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		String auth = "Bearer " + token;

		User customer = createUser("customer-list-" + java.util.UUID.randomUUID() + "@example.com", RoleName.USER);
		CustomerProfile customerProfile = new CustomerProfile(); customerProfile.setUser(customer); customerProfile.setAddress("private address"); customerProfiles.saveAndFlush(customerProfile);
		mockMvc.perform(get("/api/admin/customers").param("page","0").param("size","1").param("query","Lockout Test").header("Authorization",auth))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1));

		User providerUser=createUser("provider-list-"+java.util.UUID.randomUUID()+"@example.com",RoleName.SERVICE_PROVIDER);
		ProviderProfile provider=new ProviderProfile();provider.setUser(providerUser);provider.setBusinessName("Demo Provider");provider.setBusinessType("Repair");
		provider.setBusinessDescription("Experienced provider");provider.setYearsOfExperience(3);provider.setHouseBuildingNumber("1");provider.setStreetArea("Area");
		provider.setCity("City");provider.setState("State");provider.setPinCode("12345");provider.setGovernmentIdType("National ID");
		provider.setApprovalStatus(ProviderApprovalStatus.PENDING);provider.setIdentityVerificationStatus(IdentityVerificationStatus.PENDING);
		provider=providerProfiles.saveAndFlush(provider);
		mockMvc.perform(get("/api/admin/providers").param("page","0").param("size","1").param("query","Lockout Test").header("Authorization",auth))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1));
		mockMvc.perform(get("/api/admin/customers").param("page","-1").header("Authorization",auth))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/admin/providers").param("sortBy","password").header("Authorization",auth))
				.andExpect(status().isBadRequest());

		mockMvc.perform(patch("/api/admin/providers/{id}/approve",provider.getId()).header("Authorization",auth))
				.andExpect(status().isConflict());
		mockMvc.perform(patch("/api/admin/providers/{id}/suspend",provider.getId()).header("Authorization",auth)
				.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Violation of platform policy\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.accountStatus").value("SUSPENDED"));
		mockMvc.perform(patch("/api/admin/providers/{id}/activate",provider.getId()).header("Authorization",auth))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.accountStatus").value("ACTIVE"));
		org.junit.jupiter.api.Assertions.assertEquals(2,auditLogs.countByAdmin_Id(actionAdmin.getId()));
	}

	@Test
	void adminReviewsOnlyOwnedProviderDocumentsAndPersistsDecisionAudit() throws Exception {
		String email="admin-doc-"+java.util.UUID.randomUUID()+"@example.com";User docAdmin=createUser(email,RoleName.ADMIN);
		String token=accessToken(login(email,"CorrectPassword@123").andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
		User owner=createUser("provider-doc-"+java.util.UUID.randomUUID()+"@example.com",RoleName.SERVICE_PROVIDER);
		ProviderProfile profile=new ProviderProfile();profile.setUser(owner);profile.setBusinessName("Business");profile.setBusinessType("Repair");profile.setBusinessDescription("Bio");profile.setYearsOfExperience(2);
		profile.setHouseBuildingNumber("1");profile.setStreetArea("Area");profile.setCity("City");profile.setState("State");profile.setPinCode("12345");profile.setGovernmentIdType("ID");
		ProviderProfile saved=providerProfiles.saveAndFlush(profile);
		ProviderDocument document=new ProviderDocument();document.setProviderProfile(saved);document.setDocumentType(ProviderDocumentType.GOVERNMENT_ID);
		document.setStorageReference("private/test.pdf");document.setOriginalFileName("identity.pdf");document.setContentType("application/pdf");document.setFileSize(10L);document.setVerificationStatus(ProviderDocumentStatus.PENDING);
		document=providerDocuments.saveAndFlush(document);
		String path="/api/admin/providers/"+saved.getId()+"/documents/"+document.getId();String auth="Bearer "+token;
		mockMvc.perform(get(path).header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.data.providerId").value(owner.getId()));
		mockMvc.perform(patch(path+"/reject").header("Authorization",auth).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(patch(path+"/approve").header("Authorization",auth)).andExpect(status().isOk())
				.andExpect(jsonPath("$.data.verificationStatus").value("APPROVED"));
		org.junit.jupiter.api.Assertions.assertEquals(1,auditLogs.countByAdmin_Id(docAdmin.getId()));

		ProviderDocument legacyDocument=new ProviderDocument();legacyDocument.setProviderProfile(saved);
		legacyDocument.setDocumentType(ProviderDocumentType.BUSINESS_REGISTRATION);legacyDocument.setStorageReference("private/legacy.pdf");
		legacyDocument.setOriginalFileName("legacy.pdf");legacyDocument.setContentType("application/pdf");legacyDocument.setFileSize(10L);
		legacyDocument.setVerificationStatus(ProviderDocumentStatus.PENDING);legacyDocument=providerDocuments.saveAndFlush(legacyDocument);
		mockMvc.perform(put("/api/admin/provider-documents/{id}/reject",legacyDocument.getId()).header("Authorization",auth)
				.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Document information is not legible.\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.data.verificationStatus").value("REJECTED"));
		org.junit.jupiter.api.Assertions.assertEquals(2,auditLogs.countByAdmin_Id(docAdmin.getId()));
		mockMvc.perform(put("/api/admin/provider-documents/{id}/approve",legacyDocument.getId()).header("Authorization",auth))
				.andExpect(status().isConflict());
		org.junit.jupiter.api.Assertions.assertEquals(2,auditLogs.countByAdmin_Id(docAdmin.getId()));
		mockMvc.perform(get("/api/admin/audit-logs").param("adminId",docAdmin.getId().toString()).param("size","1")
				.header("Authorization",auth)).andExpect(status().isOk())
				.andExpect(jsonPath("$.data.content.length()").value(1))
				.andExpect(jsonPath("$.data.totalElements").value(2));
	}

	private ResultActions login(String email, String password) throws Exception {
		String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
		return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private User createLoginUser(String email) {
		return createUser(email, RoleName.USER);
	}

	private User createUser(String email, RoleName roleName) {
		Role role = roleRepository.findByName(roleName).orElseThrow();
		User user = new User();
		user.setFullName("Lockout Test");
		user.setEmail(email);
		user.setPhoneNumber("1234567890");
		user.setPassword(passwordEncoder.encode("CorrectPassword@123"));
		user.setRole(role);
		user.setIsActive(true);
		return userRepository.saveAndFlush(user);
	}

	private String accessToken(String response) throws Exception {
		String marker = "\"accessToken\":\"";
		int start = response.indexOf(marker);
		if (start < 0) throw new IllegalStateException("Login response did not contain an access token.");
		start += marker.length();
		return response.substring(start, response.indexOf('"', start));
	}

}
