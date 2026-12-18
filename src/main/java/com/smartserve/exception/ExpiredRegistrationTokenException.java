package com.smartserve.exception;
public class ExpiredRegistrationTokenException extends RuntimeException { public ExpiredRegistrationTokenException() { super("Registration verification token has expired."); } }
