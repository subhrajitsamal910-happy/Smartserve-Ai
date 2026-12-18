package com.smartserve.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Request a password-reset code")
public class ForgotPasswordRequest {
    @Schema(example = "user@example.com", format = "email")
    @NotBlank @Email @Size(max = 150)
    private String email;
}
