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
@Schema(description = "Verify the password-reset OTP")
public class VerifyResetOtpRequest {
    @NotBlank @Email @Size(max = 150)
    private String email;

    @Schema(example = "123456", minLength = 6, maxLength = 6)
    @NotBlank @Pattern(regexp = "^[0-9]{6}$")
    private String otp;
}
