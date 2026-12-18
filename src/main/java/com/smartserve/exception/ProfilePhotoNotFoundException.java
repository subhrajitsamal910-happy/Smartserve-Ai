package com.smartserve.exception;

public class ProfilePhotoNotFoundException extends RuntimeException {
    public ProfilePhotoNotFoundException() {
        super("Customer profile photo was not found.");
    }
}
