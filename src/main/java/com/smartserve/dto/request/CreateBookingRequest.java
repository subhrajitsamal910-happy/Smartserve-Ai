package com.smartserve.dto.request;

import java.time.LocalDate;
import java.time.LocalTime;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateBookingRequest {
    @NotNull private Long serviceId;
    @NotNull @FutureOrPresent private LocalDate preferredBookingDate;
    @NotNull private LocalTime preferredStartTime;
    @NotNull private LocalTime preferredEndTime;
    @NotBlank @Size(max = 500) private String serviceAddress;
    @Size(max = 2000) private String customerNotes;
    @Size(max = 2000) private String additionalRequirements;
}
