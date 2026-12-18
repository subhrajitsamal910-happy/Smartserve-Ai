package com.smartserve.dto.request;

import java.time.LocalDate;

import com.smartserve.entity.Gender;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Permitted customer profile fields; account identity and authorization fields cannot be changed here")
public class CustomerProfileUpdateRequest {
    @Schema(example = "Subhrajit", maxLength = 100)
    @NotNull @Size(min = 1, max = 100) @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]*$")
    private String firstName;

    @Schema(example = "Samal", maxLength = 100)
    @NotNull @Size(min = 1, max = 100) @Pattern(regexp = "^[\\p{L}][\\p{L} .'-]*$")
    private String lastName;

    @Schema(example = "9876543210")
    @NotNull @Pattern(regexp = "^[0-9]{10,15}$", message = "Phone number must contain 10 to 15 digits")
    private String phoneNumber;

    @NotNull
    private Gender gender;

    @NotNull @PastOrPresent
    @Schema(example = "2000-05-15", format = "date")
    private LocalDate dateOfBirth;
}
