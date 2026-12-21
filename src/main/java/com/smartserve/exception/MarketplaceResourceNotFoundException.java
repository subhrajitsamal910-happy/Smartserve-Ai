package com.smartserve.exception;

public class MarketplaceResourceNotFoundException extends RuntimeException {
    public MarketplaceResourceNotFoundException(String resource) {
        super(resource + " was not found.");
    }
}
