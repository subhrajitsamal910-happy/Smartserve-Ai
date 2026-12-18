package com.smartserve.exception;

public class ProviderDocumentNotFoundException extends RuntimeException {
    public ProviderDocumentNotFoundException() { super("Provider document was not found."); }
}
