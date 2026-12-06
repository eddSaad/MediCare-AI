package com.medicare.backend.dto.profile;

import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.entity.enums.EducationLevel;
import com.medicare.backend.entity.enums.Gender;

import java.time.LocalDate;
import java.util.List;

public record ProfileResponse(
        String firstName,
        String lastName,
        LocalDate birthDate,
        Integer age,
        Gender gender,
        EducationLevel educationLevel,
        String phone,
        String city,
        int completionPercent,
        List<String> missingFields
) {

    public static ProfileResponse from(UserProfile profile) {
        return new ProfileResponse(
                profile.getFirstName(),
                profile.getLastName(),
                profile.getBirthDate(),
                profile.getAge(),
                profile.getGender(),
                profile.getEducationLevel(),
                profile.getPhone(),
                profile.getCity(),
                profile.getCompletionPercent(),
                profile.getMissingFields()
        );
    }
}
