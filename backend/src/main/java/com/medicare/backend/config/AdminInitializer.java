package com.medicare.backend.config;

import com.medicare.backend.entity.User;
import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.entity.enums.Role;
import com.medicare.backend.repository.UserProfileRepository;
import com.medicare.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the first administrator at startup so the admin pages can be used. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitializer implements ApplicationRunner {

    private final AppProperties properties;
    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = properties.admin().email();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        User admin = userRepository.save(new User(email, passwordEncoder.encode(properties.admin().password()), Role.ADMIN));
        profileRepository.save(new UserProfile(admin));
        log.info("Default administrator created: {}", email);
    }
}
