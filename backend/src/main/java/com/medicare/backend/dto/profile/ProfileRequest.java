package com.medicare.backend.dto.profile;

import com.medicare.backend.entity.enums.EducationLevel;
import com.medicare.backend.entity.enums.Gender;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Every field is optional: the profile can be completed step by step. */
public record ProfileRequest(
        @Size(max = 80) String firstName,
        @Size(max = 80) String lastName,
        @Past LocalDate birthDate,
        Gender gender,
        EducationLevel educationLevel,
        @Pattern(regexp = "^$|^[+0-9 ]{6,20}$", message = "must be a valid phone number") String phone,
        @Size(max = 80) String city
) {
}
