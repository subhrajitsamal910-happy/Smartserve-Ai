package com.smartserve.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.smartserve.entity.PricingType;

public record MarketplaceServiceResponse(Long id, Long providerId, String providerName, Long categoryId,
        String categoryName, String serviceName, String description, BigDecimal basePrice, PricingType pricingType,
        Integer estimatedDurationMinutes, String serviceLocation, String serviceCoverageArea, boolean active,
        LocalDateTime createdAt, LocalDateTime updatedAt) { }
