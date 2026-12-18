package com.smartserve.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Set a new password using a verified, single-use reset token")
public class ResetPasswordRequest {
    @Schema(accessMode = Schema.AccessMode.WRITE_ONLY)
    @NotBlank
    private String resetToken;

    @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, example = "NewPassword@123")
    @NotBlank @Size(max = 128)
    private String newPassword;

    @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, example = "NewPassword@123")
    @NotBlank @Size(max = 128)
    private String confirmPassword;
}
