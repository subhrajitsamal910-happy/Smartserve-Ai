package com.smartserve.exception;

public class ProviderFileTooLargeException extends RuntimeException {
    public ProviderFileTooLargeException(long maxBytes) {
        super("Uploaded file exceeds the configured limit of " + maxBytes + " bytes.");
    }
}
