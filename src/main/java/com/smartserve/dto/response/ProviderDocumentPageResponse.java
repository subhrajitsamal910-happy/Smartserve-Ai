package com.smartserve.dto.response;

import java.util.List;

public record ProviderDocumentPageResponse(List<ProviderDocumentResponse> documents, int page, int size,
        long totalElements, int totalPages) { }
