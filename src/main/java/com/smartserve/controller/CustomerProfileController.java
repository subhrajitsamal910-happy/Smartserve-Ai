package com.smartserve.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.CustomerProfileUpdateRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.CustomerProfileResponse;
import com.smartserve.dto.response.ProfilePhotoContent;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.CustomerProfileService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/customer/profile")
@Tag(name = "Customer Profile", description = "Authenticated customer profile and profile-photo management")
@SecurityRequirement(name = "bearerAuth")
public class CustomerProfileController {
    private final CustomerProfileService profileService;

    public CustomerProfileController(CustomerProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    @Operation(summary = "View my customer profile")
    public ResponseEntity<ApiResponse<CustomerProfileResponse>> getProfile(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Customer profile retrieved successfully.",
                profileService.getMyProfile(currentUserId(authentication))));
    }

    @PutMapping
    @Operation(summary = "Update my customer profile", description = "Only first name, last name, phone number, gender and date of birth are editable.")
    public ResponseEntity<ApiResponse<CustomerProfileResponse>> updateProfile(Authentication authentication,
            @Valid @RequestBody CustomerProfileUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Customer profile updated successfully.",
                profileService.updateMyProfile(currentUserId(authentication), request)));
    }

    @GetMapping("/photo")
    @Operation(summary = "View my profile photo")
    public ResponseEntity<byte[]> getProfilePhoto(Authentication authentication) {
        ProfilePhotoContent photo = profileService.getMyPhoto(currentUserId(authentication));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.content());
    }

    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload my profile photo")
    public ResponseEntity<ApiResponse<CustomerProfileResponse>> uploadProfilePhoto(Authentication authentication,
            @Parameter(description = "JPEG or PNG image, max 5 MB", required = true,
                    schema = @Schema(type = "string", format = "binary"))
            @RequestPart("photo") MultipartFile photo) {
        return ResponseEntity.ok(ApiResponse.success("Customer profile photo uploaded successfully.",
                profileService.updateMyPhoto(currentUserId(authentication), photo)));
    }

    @PutMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Replace my profile photo")
    public ResponseEntity<ApiResponse<CustomerProfileResponse>> replaceProfilePhoto(Authentication authentication,
            @Parameter(description = "JPEG or PNG image, max 5 MB", required = true,
                    schema = @Schema(type = "string", format = "binary"))
            @RequestPart("photo") MultipartFile photo) {
        return ResponseEntity.ok(ApiResponse.success("Customer profile photo updated successfully.",
                profileService.updateMyPhoto(currentUserId(authentication), photo)));
    }

    @DeleteMapping("/photo")
    @Operation(summary = "Delete my profile photo")
    public ResponseEntity<ApiResponse<Void>> deleteProfilePhoto(Authentication authentication) {
        profileService.deleteMyPhoto(currentUserId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Customer profile photo deleted successfully.", null));
    }

    private Long currentUserId(Authentication authentication) {
        return ((SmartServeUserDetails) authentication.getPrincipal()).getId();
    }
}
