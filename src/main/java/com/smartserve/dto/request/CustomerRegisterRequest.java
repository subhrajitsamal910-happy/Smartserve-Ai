package com.smartserve.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(name = "CustomerRegisterRequest", description = "Required customer registration details")
public class CustomerRegisterRequest {
    @Schema(description = "Customer full name", example = "Rahul Kumar", maxLength = 100)
    @NotBlank @Size(max = 100)
    private String fullName;

    @Schema(description = "Primary 10 to 15 digit mobile number", example = "9876543210")
    @NotBlank @Pattern(regexp = "^[0-9]{10,15}$", message = "Mobile number must contain 10 to 15 digits")
    private String mobileNumber;

    @Schema(description = "Customer email address", example = "rahul@gmail.com", format = "email")
    @NotBlank @Email @Size(max = 150)
    private String email;

    @Schema(description = "Optional alternate mobile number", example = "9876543211")
    @Pattern(regexp = "^$|^[0-9]{10,15}$", message = "Alternate mobile number must contain 10 to 15 digits")
    private String alternateMobileNumber;

    @Schema(description = "Complete postal address", example = "123 Main Road, Delhi")
    @NotBlank @Size(max = 500)
    private String address;

    @Schema(description = "Strong account password", accessMode = Schema.AccessMode.WRITE_ONLY, example = "Rahul@123")
    @NotBlank
    private String password;

    @Schema(description = "Password confirmation; must match password", accessMode = Schema.AccessMode.WRITE_ONLY, example = "Rahul@123")
    @NotBlank
    private String confirmPassword;

    @Schema(description = "Trusted server-side registration verification token", accessMode = Schema.AccessMode.WRITE_ONLY)
    @NotBlank
    private String registrationVerificationToken;
}