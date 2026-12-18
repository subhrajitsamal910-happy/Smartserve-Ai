package com.smartserve.exception;

public class ProfilePhotoTooLargeException extends RuntimeException {
    public ProfilePhotoTooLargeException() {
        super("Profile photo exceeds the 5 MB limit.");
    }
}
