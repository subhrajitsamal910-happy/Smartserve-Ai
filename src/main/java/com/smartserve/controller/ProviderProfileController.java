package com.smartserve.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.ProviderProfileUpdateRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.PrivateFileContent;
import com.smartserve.dto.response.ProviderAccountResponse;
import com.smartserve.dto.response.ProviderApprovalStatusResponse;
import com.smartserve.dto.response.ProviderDocumentResponse;
import com.smartserve.dto.response.ProviderProfileCompletionResponse;
import com.smartserve.dto.response.ProviderProfileResponse;
import com.smartserve.dto.response.ProviderVerificationStatusResponse;
import com.smartserve.entity.ProviderDocumentType;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.ProviderProfileService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/provider/profile")
@Tag(name = "Provider Profile", description = "Authenticated service-provider profile and verification management")
@SecurityRequirement(name = "bearerAuth")
public class ProviderProfileController {
    private final ProviderProfileService profileService;

    public ProviderProfileController(ProviderProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    @Operation(summary = "View my provider profile")
    public ResponseEntity<ApiResponse<ProviderProfileResponse>> getProfile(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Provider profile retrieved successfully.",
                profileService.getMyProfile(currentUserId(authentication))));
    }

    @PutMapping
    @Operation(summary = "Update my provider profile", description = "Updates only personal, professional and location fields; account and approval state remain read-only.")
    public ResponseEntity<ApiResponse<ProviderProfileResponse>> updateProfile(Authentication authentication,
            @Valid @RequestBody ProviderProfileUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Provider profile updated successfully.",
                profileService.updateMyProfile(currentUserId(authentication), request)));
    }

    @GetMapping("/photo")
    @Operation(summary = "View my profile photo")
    public ResponseEntity<byte[]> getPhoto(Authentication authentication) {
        PrivateFileContent file = profileService.getMyPhoto(currentUserId(authentication));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }

    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload my profile photo")
    public ResponseEntity<ApiResponse<ProviderProfileResponse>> uploadPhoto(Authentication authentication,
            @Parameter(description = "JPEG/PNG image within the configured profile-photo size limit", required = true,
                    schema = @Schema(type = "string", format = "binary"))
            @RequestPart("photo") MultipartFile photo) {
        return ResponseEntity.ok(ApiResponse.success("Provider profile photo uploaded successfully.",
                profileService.updateMyPhoto(currentUserId(authentication), photo)));
    }

    @PutMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Replace my profile photo")
    public ResponseEntity<ApiResponse<ProviderProfileResponse>> replacePhoto(Authentication authentication,
            @Parameter(description = "JPEG/PNG replacement image within the configured size limit", required = true,
                    schema = @Schema(type = "string", format = "binary"))
            @RequestPart("photo") MultipartFile photo) {
        return ResponseEntity.ok(ApiResponse.success("Provider profile photo updated successfully.",
                profileService.updateMyPhoto(currentUserId(authentication), photo)));
    }

    @DeleteMapping("/photo")
    @Operation(summary = "Delete my profile photo", description = "Rejected because a provider profile photo is mandatory; upload a replacement instead.")
    public ResponseEntity<ApiResponse<Void>> deletePhoto(Authentication authentication) {
        profileService.deleteMyPhoto(currentUserId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Provider profile photo deleted successfully.", null));
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Submit a verification document", description = "Uploads a private verification document as PENDING. Submission does not approve it.")
    public ResponseEntity<ApiResponse<ProviderDocumentResponse>> uploadDocument(Authentication authentication,
            @RequestParam ProviderDocumentType documentType,
            @Parameter(description = "PDF, JPEG or PNG document within the configured document size limit", required = true,
                    schema = @Schema(type = "string", format = "binary"))
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success("Provider document submitted for review.",
                profileService.uploadDocument(currentUserId(authentication), documentType, file)));
    }

    @GetMapping("/documents")
    @Operation(summary = "List my verification documents")
    public ResponseEntity<ApiResponse<java.util.List<ProviderDocumentResponse>>> listDocuments(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Provider documents retrieved successfully.",
                profileService.listDocuments(currentUserId(authentication))));
    }

    @GetMapping("/documents/{documentId}/file")
    @Operation(summary = "Download my private verification document")
    public ResponseEntity<byte[]> downloadDocument(Authentication authentication, @PathVariable Long documentId) {
        PrivateFileContent file = profileService.getDocument(currentUserId(authentication), documentId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore())
                .body(file.content());
    }

    @DeleteMapping("/documents/{documentId}")
    @Operation(summary = "Withdraw my unapproved document", description = "Approved documents are immutable; resubmit a replacement for review instead.")
    public ResponseEntity<ApiResponse<Void>> deleteDocument(Authentication authentication, @PathVariable Long documentId) {
        profileService.deleteDocument(currentUserId(authentication), documentId);
        return ResponseEntity.ok(ApiResponse.success("Provider document withdrawn.", null));
    }

    @GetMapping("/verification-status")
    @Operation(summary = "View my verification status")
    public ResponseEntity<ApiResponse<ProviderVerificationStatusResponse>> verification(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Provider verification status retrieved successfully.",
                profileService.getVerificationStatus(currentUserId(authentication))));
    }

    @GetMapping("/approval-status")
    @Operation(summary = "View my approval status", description = "Read-only; providers cannot approve themselves.")
    public ResponseEntity<ApiResponse<ProviderApprovalStatusResponse>> approval(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Provider approval status retrieved successfully.",
                profileService.getApprovalStatus(currentUserId(authentication))));
    }

    @GetMapping("/completion")
    @Operation(summary = "View my profile completion")
    public ResponseEntity<ApiResponse<ProviderProfileCompletionResponse>> completion(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Provider profile completion retrieved successfully.",
                profileService.getCompletion(currentUserId(authentication))));
    }

    @GetMapping("/account")
    @Operation(summary = "View read-only account information")
    public ResponseEntity<ApiResponse<ProviderAccountResponse>> account(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Provider account information retrieved successfully.",
                profileService.getAccount(currentUserId(authentication))));
    }

    private Long currentUserId(Authentication authentication) {
        return ((SmartServeUserDetails) authentication.getPrincipal()).getId();
    }
}
