package com.smartserve.dto.response;

import java.time.LocalDateTime;

public record AdminProfileResponse(Long id, String name, String email, String role,
        String accountStatus, LocalDateTime registrationDate) { }
