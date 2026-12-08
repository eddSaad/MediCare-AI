package com.medicare.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "nutrition_profiles",
        uniqueConstraints = @UniqueConstraint(name = "uk_nutrition_profiles_user_id", columnNames = "user_id"))
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class NutritionProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "profile_data", nullable = false)
    private String profileData;

    @Version
    @Column(nullable = false)
    private long revision;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public NutritionProfile(User user, String profileData) {
        this.user = user;
        this.profileData = profileData;
    }

    public void replaceProfileData(String profileData) {
        this.profileData = profileData;
    }

    public long publicVersion() {
        // Zero denotes an account with no saved profile.
        return revision + 1;
    }
}
