package com.smartserve.service;

public interface RegistrationOtpEmailService {
    void sendRegistrationOtp(String email, String otp);
    void sendPasswordResetOtp(String email, String otp);
}
