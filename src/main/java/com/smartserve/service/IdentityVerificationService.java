package com.smartserve.service;

public interface IdentityVerificationService {
    void validateVerifiedIdentity(String email, String verificationReference);
}
