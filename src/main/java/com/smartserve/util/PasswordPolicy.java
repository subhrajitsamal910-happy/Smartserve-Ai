package com.smartserve.util;

import com.smartserve.exception.InvalidPasswordException;

public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static void validate(String password, String confirmPassword) {
        if (password == null || confirmPassword == null) throw new InvalidPasswordException("Password and confirm password are required.");
        if (!password.equals(confirmPassword)) throw new InvalidPasswordException("Password and confirm password do not match.");
        if (password.length() < 8) throw new InvalidPasswordException("Password must be at least 8 characters.");
        if (!password.matches(".*[A-Z].*") || !password.matches(".*[a-z].*")
                || !password.matches(".*[0-9].*") || !password.matches(".*[^A-Za-z0-9].*")) {
            throw new InvalidPasswordException("Password must contain uppercase, lowercase, number and special character.");
        }
    }
}
