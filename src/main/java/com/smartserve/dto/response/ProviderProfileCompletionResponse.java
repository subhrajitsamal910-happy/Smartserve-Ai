package com.smartserve.dto.response;

import java.util.List;

public record ProviderProfileCompletionResponse(int completionPercentage, int completedFields,
        int totalFields, List<String> missingFields) { }
