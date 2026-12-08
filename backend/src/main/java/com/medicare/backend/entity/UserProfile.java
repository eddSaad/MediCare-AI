package com.medicare.backend.entity;

import com.medicare.backend.entity.enums.EducationLevel;
import com.medicare.backend.entity.enums.Gender;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

/** "Complete your profile" information, one profile per user. */
@Entity
@Table(name = "user_profiles")
@Getter
@Setter
@NoArgsConstructor
public class UserProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    private String firstName;
    private String lastName;
    private LocalDate birthDate;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    private EducationLevel educationLevel;

    private String phone;
    private String city;

    public UserProfile(User user) {
        this.user = user;
    }

    /** Age in full years, or null when the birth date is unknown. */
    public Integer getAge() {
        return birthDate == null ? null : Period.between(birthDate, LocalDate.now()).getYears();
    }

    /** Names of the profile fields that are still empty. */
    public List<String> getMissingFields() {
        List<String> missing = new ArrayList<>();
        if (isBlank(firstName)) missing.add("firstName");
        if (isBlank(lastName)) missing.add("lastName");
        if (birthDate == null) missing.add("birthDate");
        if (gender == null) missing.add("gender");
        if (educationLevel == null) missing.add("educationLevel");
        if (isBlank(phone)) missing.add("phone");
        if (isBlank(city)) missing.add("city");
        return missing;
    }

    /** Share of filled fields, from 0 to 100. */
    public int getCompletionPercent() {
        int total = 7;
        return Math.round((total - getMissingFields().size()) * 100f / total);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
