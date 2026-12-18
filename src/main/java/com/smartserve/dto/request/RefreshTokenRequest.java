package com.smartserve.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Refresh-token exchange request")
public class RefreshTokenRequest {
    @Schema(description = "Opaque refresh token returned by login or the previous refresh operation", example = "<refresh-token>", writeOnly = true)
    @NotBlank
    private String refreshToken;
}
