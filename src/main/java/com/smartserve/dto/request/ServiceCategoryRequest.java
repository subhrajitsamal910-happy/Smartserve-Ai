package com.smartserve.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ServiceCategoryRequest {
    @NotBlank @Size(max = 120)
    private String name;
    @Size(max = 1000)
    private String description;
    @Size(max = 500)
    private String imageUrl;
}
