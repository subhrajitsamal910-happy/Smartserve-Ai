package com.smartserve.service;

import com.smartserve.dto.request.ResetPasswordRequest;

public interface PasswordResetService {
    void requestOtp(String email);
    String verifyOtp(String email, String otp);
    void resetPassword(ResetPasswordRequest request);
}
