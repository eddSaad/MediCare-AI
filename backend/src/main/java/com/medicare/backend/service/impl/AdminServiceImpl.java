package com.medicare.backend.service.impl;

import com.medicare.backend.dto.admin.AdminStatsResponse;
import com.medicare.backend.dto.admin.AdminUserResponse;
import com.medicare.backend.dto.common.PageResponse;
import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.entity.enums.RiskLabel;
import com.medicare.backend.entity.enums.Role;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.prediction.StaticPredictionClient;
import com.medicare.backend.repository.RiskAssessmentRepository;
import com.medicare.backend.repository.RiskAssessmentRepository.UserActivity;
import com.medicare.backend.repository.UserProfileRepository;
import com.medicare.backend.repository.UserRepository;
import com.medicare.backend.security.CurrentUser;
import com.medicare.backend.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private final CurrentUser currentUser;
    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final RiskAssessmentRepository assessmentRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> searchUsers(String search, Role role, Boolean enabled, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "user.createdAt"));
        Page<UserProfile> profiles = profileRepository.search(search == null ? "" : search.trim(), role, enabled, pageable);

        // One query for the activity of the whole page
        List<Long> userIds = profiles.map(p -> p.getUser().getId()).getContent();
        Map<Long, UserActivity> activity = userIds.isEmpty() ? Map.of()
                : assessmentRepository.findActivity(userIds).stream()
                        .collect(Collectors.toMap(UserActivity::getUserId, Function.identity()));

        return PageResponse.from(profiles.map(profile -> toResponse(profile, activity.get(profile.getUser().getId()))));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserResponse getUser(Long userId) {
        return toResponse(findProfile(userId));
    }

    @Override
    @Transactional
    public AdminUserResponse updateStatus(Long userId, boolean enabled) {
        preventSelfChange(userId);
        UserProfile profile = findProfile(userId);
        profile.getUser().setEnabled(enabled);
        return toResponse(profile);
    }

    @Override
    @Transactional
    public AdminUserResponse updateRole(Long userId, Role role) {
        preventSelfChange(userId);
        UserProfile profile = findProfile(userId);
        profile.getUser().setRole(role);
        return toResponse(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminStatsResponse getStats() {
        String preview = StaticPredictionClient.MODEL_NAME;
        return new AdminStatsResponse(
                userRepository.count(),
                userRepository.countByEnabled(true),
                userRepository.countByEnabled(false),
                userRepository.countByRole(Role.ADMIN),
                assessmentRepository.count(),
                assessmentRepository.countByModelName(preview),
                assessmentRepository.countByRiskLabelAndModelNameNot(RiskLabel.LOW, preview),
                assessmentRepository.countByRiskLabelAndModelNameNot(RiskLabel.MEDIUM, preview),
                assessmentRepository.countByRiskLabelAndModelNameNot(RiskLabel.HIGH, preview)
        );
    }

    // An admin cannot disable or demote themself, so there is always at least one admin
    private void preventSelfChange(Long userId) {
        if (userId.equals(currentUser.id())) {
            throw ApiException.badRequest("self_change", "You cannot change your own role or status");
        }
    }

    private UserProfile findProfile(Long userId) {
        return profileRepository.findByUserId(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
    }

    private AdminUserResponse toResponse(UserProfile profile) {
        List<UserActivity> activity = assessmentRepository.findActivity(List.of(profile.getUser().getId()));
        return toResponse(profile, activity.isEmpty() ? null : activity.getFirst());
    }

    private static AdminUserResponse toResponse(UserProfile profile, UserActivity activity) {
        return activity == null
                ? AdminUserResponse.from(profile, 0, null)
                : AdminUserResponse.from(profile, activity.getCount(), activity.getLastAt());
    }
}
