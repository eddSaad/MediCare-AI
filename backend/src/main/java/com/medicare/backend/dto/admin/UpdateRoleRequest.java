package com.medicare.backend.dto.admin;

import com.medicare.backend.entity.enums.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateRoleRequest(@NotNull Role role) {
}
