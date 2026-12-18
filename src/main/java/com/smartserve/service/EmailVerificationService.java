package com.smartserve.service;

public interface EmailVerificationService {
    void consumeVerifiedToken(String email, String registrationVerificationToken);
}
