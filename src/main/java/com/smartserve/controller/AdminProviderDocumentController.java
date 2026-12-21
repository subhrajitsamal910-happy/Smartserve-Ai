package com.smartserve.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.request.ProviderDocumentRejectionRequest;
import com.smartserve.dto.response.AdminProviderDocumentResponse;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.PrivateFileContent;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.AdminManagementService;
import com.smartserve.service.ProviderProfileService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/provider-documents")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Provider Documents", description = "Review provider verification documents")
public class AdminProviderDocumentController {
    private final ProviderProfileService profileService;
    private final AdminManagementService adminService;

    public AdminProviderDocumentController(ProviderProfileService profileService, AdminManagementService adminService) {
        this.profileService = profileService;
        this.adminService = adminService;
    }

    @GetMapping("/pending")
    @Operation(summary = "List pending provider documents")
    public ResponseEntity<ApiResponse<java.util.List<AdminProviderDocumentResponse>>> pending() {
        return ResponseEntity.ok(ApiResponse.success("Pending provider documents retrieved.",
                profileService.listPendingDocuments()));
    }

    @GetMapping("/{documentId}")
    @Operation(summary = "View a provider document submission")
    public ResponseEntity<ApiResponse<AdminProviderDocumentResponse>> get(@PathVariable Long documentId) {
        return ResponseEntity.ok(ApiResponse.success("Provider document retrieved.",
                profileService.getAdminDocument(documentId)));
    }

    @GetMapping("/{documentId}/file")
    @Operation(summary = "Download a private provider document")
    public ResponseEntity<byte[]> download(@PathVariable Long documentId) {
        PrivateFileContent file = profileService.getAdminDocumentFile(documentId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore())
                .body(file.content());
    }

    @PutMapping("/{documentId}/approve")
    @Operation(summary = "Approve a pending provider document")
    public ResponseEntity<ApiResponse<AdminProviderDocumentResponse>> approve(Authentication authentication,
            @PathVariable Long documentId) {
        return ResponseEntity.ok(ApiResponse.success("Provider document approved.",
                adminService.auditDocumentDecisionById(currentUserId(authentication), documentId, true, null)));
    }

    @PutMapping("/{documentId}/reject")
    @Operation(summary = "Reject a pending provider document")
    public ResponseEntity<ApiResponse<AdminProviderDocumentResponse>> reject(Authentication authentication,
            @PathVariable Long documentId, @Valid @RequestBody ProviderDocumentRejectionRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Provider document rejected.",
                adminService.auditDocumentDecisionById(currentUserId(authentication), documentId, false, request.getReason())));
    }

    private Long currentUserId(Authentication authentication) {
        return ((SmartServeUserDetails) authentication.getPrincipal()).getId();
    }
}
