package com.smartserve.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProviderDocumentRejectionRequest {
    @NotBlank(message = "A rejection reason is required.")
    @Size(min = 10, max = 500, message = "Rejection reason must be between 10 and 500 characters.")
    private String reason;
}
