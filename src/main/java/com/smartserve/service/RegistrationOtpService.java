package com.smartserve.service;

public interface RegistrationOtpService {
    void send(String email, boolean resend);
    String verify(String email, String otp);
}
