package com.smartserve.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(name = "ProviderRegisterRequest", description = "Complete service provider registration JSON submitted with multipart files")
public class ProviderRegisterRequest {
    @Valid
    private Personal personal = new Personal();
    @Valid
    private Business business = new Business();
    @Valid
    private Address address = new Address();
    @Valid
    private Service service = new Service();
    @Valid
    private Identity identity = new Identity();
    @Valid
    private Terms terms = new Terms();

    @Schema(description = "Strong account password", accessMode = Schema.AccessMode.WRITE_ONLY, example = "Amit@1234")
    @NotBlank private String password;
    @Schema(description = "Password confirmation; must match password", accessMode = Schema.AccessMode.WRITE_ONLY, example = "Amit@1234")
    @NotBlank private String confirmPassword;
    @Schema(description = "Trusted server-side email registration verification token", accessMode = Schema.AccessMode.WRITE_ONLY)
    @NotBlank private String registrationVerificationToken;

    @Getter @Setter
    public static class Personal {
        @NotBlank @Size(max = 100) private String fullName;
        @NotBlank @Pattern(regexp = "^[0-9]{10,15}$") private String mobileNumber;
        @NotBlank @Email @Size(max = 150) private String email;
        @Pattern(regexp = "^$|^[0-9]{10,15}$") private String alternateMobileNumber;
    }

    @Getter @Setter
    public static class Business {
        @NotBlank @Size(max = 150) private String businessName;
        @NotBlank @Size(max = 50) private String businessType;
        @NotBlank @Size(max = 1000) private String businessDescription;
        @jakarta.validation.constraints.NotNull private Integer yearsOfExperience;
        @Pattern(regexp = "^$|^[0-9]{10,15}$") private String businessContactNumber;
        @Email @Size(max = 150) private String businessEmail;
        @Size(max = 255) private String website;
    }

    @Getter @Setter
    public static class Address {
        @NotBlank @Size(max = 100) private String houseBuildingNumber;
        @NotBlank @Size(max = 200) private String streetArea;
        @NotBlank @Size(max = 100) private String city;
        @NotBlank @Size(max = 100) private String state;
        @NotBlank @Pattern(regexp = "^[0-9]{5,10}$") private String pinCode;
        @NotBlank @Size(max = 50) private String governmentIdType;
        @Schema(description = "Government identity number; not exposed in registration responses", writeOnly = true)
        @NotBlank @Size(max = 30) private String governmentIdNumber;
    }

    @Getter @Setter
    public static class Service {
        @NotBlank @Size(max = 100) private String serviceCategory;
        @NotBlank @Size(max = 500) private String specificServicesOffered;
        @NotBlank @Size(max = 1000) private String serviceDescription;
        @NotBlank @Size(max = 200) private String serviceLocation;
        @NotBlank @Size(max = 200) private String serviceCoverageArea;
        @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero
        private java.math.BigDecimal startingPrice;
        @NotBlank @Size(max = 100) private String workingDays;
        @NotBlank @Size(max = 100) private String workingHours;
        @jakarta.validation.constraints.NotNull private Boolean homeServiceAvailable;
    }

    @Getter @Setter
    public static class Identity {
        @Schema(description = "Authorized external identity-verification reference; never send Aadhaar verification as a frontend boolean", writeOnly = true)
        @NotBlank private String aadhaarVerificationReference;
    }

    @Getter @Setter
    public static class Terms {
        @AssertTrue(message = "Terms and Conditions must be accepted") private boolean accepted;
        @NotBlank private String termsVersion;
    }
}