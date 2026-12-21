package com.smartserve.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BookingReasonRequest {
    @NotBlank @Size(min = 10, max = 500)
    private String reason;
}
