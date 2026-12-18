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
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

	private ResultActions login(String email, String password) throws Exception {
		String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
		return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private User createLoginUser(String email) {
		Role role = roleRepository.findByName(RoleName.USER).orElseThrow();
		User user = new User();
		user.setFullName("Lockout Test");
		user.setEmail(email);
		user.setPhoneNumber("1234567890");
		user.setPassword(passwordEncoder.encode("CorrectPassword@123"));
		user.setRole(role);
		user.setIsActive(true);
		return userRepository.saveAndFlush(user);
	}

}
