package com.smartserve.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ProviderRegisterResponse {
    private Long id;
    private String fullName;
    private String email;
    private String role;
    private String approvalStatus;
}
