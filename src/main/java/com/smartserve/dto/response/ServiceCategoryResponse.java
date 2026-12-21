package com.smartserve.dto.response;

import java.time.LocalDateTime;

public record ServiceCategoryResponse(Long id, String name, String description, String imageUrl,
        boolean active, LocalDateTime createdAt, LocalDateTime updatedAt) { }
