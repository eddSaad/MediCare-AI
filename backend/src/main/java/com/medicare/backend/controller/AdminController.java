package com.medicare.backend.controller;

import com.medicare.backend.dto.admin.AdminStatsResponse;
import com.medicare.backend.dto.admin.AdminUserResponse;
import com.medicare.backend.dto.admin.UpdateRoleRequest;
import com.medicare.backend.dto.admin.UpdateStatusRequest;
import com.medicare.backend.dto.common.PageResponse;
import com.medicare.backend.entity.enums.Role;
import com.medicare.backend.service.AdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** User management, restricted to ADMIN (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/users")
    public PageResponse<AdminUserResponse> searchUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.searchUsers(search, role, enabled, page, Math.min(size, 100));
    }

    @GetMapping("/users/{id}")
    public AdminUserResponse getUser(@PathVariable Long id) {
        return adminService.getUser(id);
    }

    @PatchMapping("/users/{id}/status")
    public AdminUserResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request) {
        return adminService.updateStatus(id, request.enabled());
    }

    @PatchMapping("/users/{id}/role")
    public AdminUserResponse updateRole(@PathVariable Long id, @Valid @RequestBody UpdateRoleRequest request) {
        return adminService.updateRole(id, request.role());
    }

    @GetMapping("/stats")
    public AdminStatsResponse getStats() {
        return adminService.getStats();
    }
}
