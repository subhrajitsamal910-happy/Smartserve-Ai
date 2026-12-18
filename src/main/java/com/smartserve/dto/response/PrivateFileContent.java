package com.smartserve.dto.response;

public record PrivateFileContent(byte[] content, String contentType, String fileName) { }
