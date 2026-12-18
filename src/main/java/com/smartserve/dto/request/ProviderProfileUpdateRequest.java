package com.smartserve.dto.request;

import java.time.LocalDate;
import java.util.List;

import com.smartserve.entity.Gender;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Provider-editable profile fields only; email, role, statuses and admin decisions are read-only")
public class ProviderProfileUpdateRequest {
    @NotBlank @Size(max = 100) @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]*$")
    private String firstName;
    @NotBlank @Size(max = 100) @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]*$")
    private String lastName;
    @NotBlank @Pattern(regexp = "^[0-9]{10,15}$")
    private String phoneNumber;
    @NotNull private Gender gender;
    @NotNull @PastOrPresent private LocalDate dateOfBirth;

    @Size(max = 1000)
    private String professionalBio;
    @NotNull @Min(0) @Max(70)
    private Integer experienceYears;
    @NotEmpty @Size(max = 20)
    private List<@NotBlank @Size(max = 80) String> skills;
    @Size(max = 150)
    private String qualification;

    @NotBlank @Size(max = 100) private String state;
    @NotBlank @Size(max = 100) private String city;
    @NotBlank @Size(max = 200) private String area;
    @NotBlank @Pattern(regexp = "^[0-9]{5,10}$") private String postalCode;
}
