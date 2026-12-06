package com.medicare.backend.service;

import com.medicare.backend.dto.admin.AdminStatsResponse;
import com.medicare.backend.dto.admin.AdminUserResponse;
import com.medicare.backend.dto.common.PageResponse;
import com.medicare.backend.entity.enums.Role;

public interface AdminService {

    PageResponse<AdminUserResponse> searchUsers(String search, Role role, Boolean enabled, int page, int size);

    AdminUserResponse getUser(Long userId);

    AdminUserResponse updateStatus(Long userId, boolean enabled);

    AdminUserResponse updateRole(Long userId, Role role);

    AdminStatsResponse getStats();
}
