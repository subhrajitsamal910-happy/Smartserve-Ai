package com.smartserve.dto.request;

import java.math.BigDecimal;
import com.smartserve.entity.PricingType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProviderServiceRequest {
    @NotNull private Long categoryId;
    @NotBlank @Size(max = 150) private String serviceName;
    @NotBlank @Size(max = 1000) private String description;
    @NotNull @DecimalMin(value = "0.00") private BigDecimal basePrice;
    @NotNull private PricingType pricingType;
    @Positive private Integer estimatedDurationMinutes;
    @NotBlank @Size(max = 200) private String serviceLocation;
    @NotBlank @Size(max = 200) private String serviceCoverageArea;
    @NotBlank @Size(max = 100) private String workingDays;
    @NotBlank @Size(max = 100) private String workingHours;
    @NotNull private Boolean homeServiceAvailable;
}
