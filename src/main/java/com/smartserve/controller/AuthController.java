package com.smartserve.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;

import com.smartserve.dto.request.LoginRequest;
import com.smartserve.dto.request.RefreshTokenRequest;
import com.smartserve.dto.request.SendOtpRequest;
import com.smartserve.dto.request.VerifyOtpRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.AuthenticationResponse;
import com.smartserve.dto.response.AuthenticatedUserResponse;
import com.smartserve.service.AuthenticationService;
import com.smartserve.service.RegistrationOtpService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication APIs", description = "Email verification, login, token lifecycle, and current-user APIs")
public class AuthController {
    private final RegistrationOtpService otpService;
    private final AuthenticationService authenticationService;

    public AuthController(RegistrationOtpService otpService, AuthenticationService authenticationService) {
        this.otpService = otpService;
        this.authenticationService = authenticationService;
    }

    @PostMapping("/send-otp")
    @Operation(summary = "Send registration OTP", description = "Public endpoint. Sends a verification code to an eligible email address; response text does not disclose whether the address is registered.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "OTP request accepted"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Email is missing or invalid"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OTP send limit or cooldown exceeded")
    })
    public ResponseEntity<ApiResponse<Void>> sendOtp(@Valid @RequestBody SendOtpRequest request) {
        otpService.send(request.getEmail(), false);
        return ResponseEntity.accepted().body(ApiResponse.success(
                "If the address can be registered, a verification code will be sent.", null));
    }

    @PostMapping("/resend-otp")
    @Operation(summary = "Resend registration OTP", description = "Public endpoint. Requests another verification code for the supplied email, subject to cooldown and send-window limits.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "202", description = "OTP request accepted"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Email is missing or invalid"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OTP send limit or cooldown exceeded")
    })
    public ResponseEntity<ApiResponse<Void>> resendOtp(@Valid @RequestBody SendOtpRequest request) {
        otpService.send(request.getEmail(), true);
        return ResponseEntity.accepted().body(ApiResponse.success(
                "If the address can be registered, a verification code will be sent.", null));
    }

    @PostMapping("/verify-otp")
    @Operation(summary = "Verify registration OTP", description = "Public endpoint. A valid six-digit OTP returns a short-lived registration verification token required by customer/provider registration.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Email verified; registration verification token returned"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "OTP or request is invalid or expired"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "429", description = "OTP verification attempt limit exceeded")
    })
    public ResponseEntity<ApiResponse<RegistrationVerificationResponse>> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest request) {
        String token = otpService.verify(request.getEmail(), request.getOtp());
        return ResponseEntity.ok(ApiResponse.success("Email verified. Continue registration.",
                new RegistrationVerificationResponse(token)));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in", description = "Public endpoint. Returns a JWT accessToken, opaque refreshToken, token type, access-token lifetime in seconds, and authenticated user details.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Login successful; access and refresh tokens returned"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Email or password is missing or invalid"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Credentials are invalid or the account cannot log in")
    })
    public ResponseEntity<ApiResponse<AuthenticationResponse>> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Login successful", authenticationService.login(request)));
    }

    @PostMapping("/refresh-token")
    @Operation(summary = "Refresh JWT tokens", description = "Public endpoint. Exchanges a valid refresh token for a new access/refresh-token pair; the previous refresh session is rotated.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Token pair refreshed"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Refresh token is missing or invalid"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Refresh token is expired, revoked, or invalid")
    })
    public ResponseEntity<ApiResponse<AuthenticationResponse>> refresh(
            @Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Token refreshed successfully",
                authenticationService.refresh(request.getRefreshToken())));
    }

    @PostMapping("/logout")
    @Operation(summary = "Log out", description = "Requires a valid JWT access token. Revokes the current refresh-token session.", security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Logout successful"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Access token is missing, invalid, expired, or revoked")
    })
    public ResponseEntity<ApiResponse<Void>> logout(Authentication authentication) {
        authenticationService.logout(authentication);
        return ResponseEntity.ok(ApiResponse.success("Logout successful", null));
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user", description = "Requires a valid JWT access token. Returns the authenticated user's public profile and role.", security = @SecurityRequirement(name = "bearerAuth"))
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Current user returned"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Access token is missing, invalid, expired, or revoked")
    })
    public ResponseEntity<ApiResponse<AuthenticatedUserResponse>> me(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("User details retrieved successfully",
                authenticationService.currentUser(authentication)));
    }

    public record RegistrationVerificationResponse(String registrationVerificationToken) { }
}
