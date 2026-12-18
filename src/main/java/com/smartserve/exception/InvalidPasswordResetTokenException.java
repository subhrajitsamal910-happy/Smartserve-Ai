package com.smartserve.exception;

public class InvalidPasswordResetTokenException extends RuntimeException {
    public InvalidPasswordResetTokenException() {
        super("The password-reset request is invalid or expired.");
    }
}
