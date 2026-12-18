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
@Schema(description = "Email and one-time code received for registration verification")
public class VerifyOtpRequest {
    @Schema(description = "Email address used to request the OTP", example = "user@example.com", format = "email", maxLength = 150)
    @NotBlank @Email @Size(max = 150)
    private String email;

    @Schema(description = "Six-digit OTP sent to the email address", example = "123456", pattern = "^[0-9]{6}$")
    @NotBlank @Pattern(regexp = "^[0-9]{6}$")
    private String otp;
}
