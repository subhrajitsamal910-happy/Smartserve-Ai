package com.smartserve.dto.response;

import java.time.LocalDateTime;

public record AdminCustomerResponse(Long id, String name, String email, String phoneNumber,
        String accountStatus, LocalDateTime registrationDate) { }
