package com.smartserve.exception;

public class ProviderProfileNotFoundException extends RuntimeException {
    public ProviderProfileNotFoundException() { super("Service provider profile was not found."); }
}
