package com.smartserve.exception;
public class EmailNotVerifiedException extends RuntimeException { public EmailNotVerifiedException() { super("Please verify your email before registration."); } }
