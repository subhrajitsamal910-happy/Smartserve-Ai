package com.smartserve.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.request.CustomerRegisterRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.CustomerRegisterResponse;
import com.smartserve.service.CustomerRegistrationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth/customer")
@Tag(name = "Customer Authentication", description = "Customer account registration APIs")
public class CustomerAuthController {
    private final CustomerRegistrationService registrationService;

    public CustomerAuthController(CustomerRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/register")
    @Operation(
            summary = "Register a customer",
            description = "Public endpoint. Creates a USER account only after server-side email verification and validates all customer details.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Customer registered successfully",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid request or weak/mismatched password",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Email verification required",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email is already registered",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Internal server error",
                content = @Content(schema = @Schema(implementation = com.smartserve.dto.response.ApiResponse.class)))
    })
    public ResponseEntity<ApiResponse<CustomerRegisterResponse>> register(
            @Valid @RequestBody CustomerRegisterRequest request) {
        CustomerRegisterResponse response = registrationService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Customer registered successfully.", response));
    }
}