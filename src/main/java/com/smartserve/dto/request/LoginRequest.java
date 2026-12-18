package com.smartserve.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "User credentials for login")
public class LoginRequest {
    @Schema(description = "Registered account email", example = "user@example.com", format = "email", maxLength = 150)
    @NotBlank @Email @Size(max = 150)
    private String email;
    @Schema(description = "Account password", example = "User@123", maxLength = 128, writeOnly = true)
    @NotBlank @Size(max = 128)
    private String password;
}
