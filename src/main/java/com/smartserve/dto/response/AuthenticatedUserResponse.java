package com.smartserve.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Public profile of the authenticated user")
public record AuthenticatedUserResponse(Long id, String name, String email, String phone, String role) { }
