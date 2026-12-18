package com.smartserve.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Authentication result containing access and refresh tokens")
public record AuthenticationResponse(
        @Schema(description = "JWT access token; send it in the Authorization header as Bearer <token>") String accessToken,
        @Schema(description = "Opaque refresh token used only at POST /api/auth/refresh-token") String refreshToken,
        @Schema(description = "Authorization scheme", example = "Bearer") String tokenType,
        @Schema(description = "Access-token lifetime in seconds", example = "900") long expiresIn,
        @Schema(description = "Fixed expiration time of the login session; token refresh does not change it") Instant sessionExpiresAt,
        @Schema(description = "Authenticated user's public profile") AuthenticatedUserResponse user) { }
