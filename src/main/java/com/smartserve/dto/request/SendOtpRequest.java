package com.smartserve.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Email address for registration OTP delivery")
public class SendOtpRequest {
    @Schema(description = "Email address to verify", example = "user@example.com", format = "email", maxLength = 150)
    @NotBlank @Email @Size(max = 150)
    private String email;
}
