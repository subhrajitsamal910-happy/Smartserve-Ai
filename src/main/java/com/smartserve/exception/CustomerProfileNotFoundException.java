package com.smartserve.exception;

public class CustomerProfileNotFoundException extends RuntimeException {
    public CustomerProfileNotFoundException() {
        super("Customer profile was not found.");
    }
}
