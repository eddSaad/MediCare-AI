package com.medicare.backend.repository;

import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.entity.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {

    Optional<UserProfile> findByUserId(Long userId);

    /** Admin search: text on email or name, optional role and status filters. */
    @Query(value = """
            select p from UserProfile p join fetch p.user u
            where (:role is null or u.role = :role)
              and (:enabled is null or u.enabled = :enabled)
              and (lower(u.email) like lower(concat('%', :search, '%'))
                   or lower(concat(coalesce(p.firstName, ''), ' ', coalesce(p.lastName, '')))
                      like lower(concat('%', :search, '%')))
            """,
            countQuery = """
            select count(p) from UserProfile p join p.user u
            where (:role is null or u.role = :role)
              and (:enabled is null or u.enabled = :enabled)
              and (lower(u.email) like lower(concat('%', :search, '%'))
                   or lower(concat(coalesce(p.firstName, ''), ' ', coalesce(p.lastName, '')))
                      like lower(concat('%', :search, '%')))
            """)
    Page<UserProfile> search(String search, Role role, Boolean enabled, Pageable pageable);
}
