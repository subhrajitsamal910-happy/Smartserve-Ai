package com.smartserve.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.ProviderRegisterRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.ProviderRegisterResponse;
import com.smartserve.service.ProviderRegistrationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth/provider")
@Tag(name = "Service Provider Authentication", description = "Service provider account registration APIs")
public class ProviderAuthController {
    private final ProviderRegistrationService registrationService;

    public ProviderAuthController(ProviderRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping(value = "/register", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Submit service provider registration",
            description = "Public endpoint. Creates a PENDING service provider account after email verification, identity-verification, terms, password and document validation.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Provider registration submitted successfully",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request, file, password, terms or identity verification",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Email verification required",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email is already registered",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Internal server error",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class)))
    })
    public ResponseEntity<ApiResponse<ProviderRegisterResponse>> register(
            @Parameter(description = "Complete provider registration JSON", required = true)
            @Valid @RequestPart("request") ProviderRegisterRequest request,
            @Parameter(description = "Mandatory JPEG or PNG profile photo", required = true)
            @RequestPart("profilePhoto") MultipartFile profilePhoto,
            @Parameter(description = "Mandatory government ID JPEG or PDF document", required = true)
            @RequestPart("governmentIdDocument") MultipartFile governmentIdDocument,
            @Parameter(description = "Optional business registration JPEG or PDF document", required = false)
            @RequestPart(value = "businessRegistrationDocument", required = false) MultipartFile businessRegistrationDocument) {
        ProviderRegisterResponse response = registrationService.register(request, profilePhoto,
                governmentIdDocument, businessRegistrationDocument);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Service provider registration submitted successfully. Waiting for admin approval.", response));
    }
}