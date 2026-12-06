package com.medicare.backend.repository;

import com.medicare.backend.entity.User;
import com.medicare.backend.entity.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByEnabled(boolean enabled);

    long countByRole(Role role);
}
