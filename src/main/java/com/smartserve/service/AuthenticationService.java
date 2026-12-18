package com.smartserve.service;

import org.springframework.security.core.Authentication;

import com.smartserve.dto.request.LoginRequest;
import com.smartserve.dto.response.AuthenticationResponse;
import com.smartserve.dto.response.AuthenticatedUserResponse;

public interface AuthenticationService {
    AuthenticationResponse login(LoginRequest request);
    AuthenticationResponse refresh(String rawRefreshToken);
    void logout(Authentication authentication);
    AuthenticatedUserResponse currentUser(Authentication authentication);
}
