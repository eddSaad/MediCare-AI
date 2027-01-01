package com.medicare.backend.security;

import com.medicare.backend.entity.User;
import com.medicare.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Reads the account behind a valid token on every request. A deleted or disabled account gets 401,
 * and the role is the current one in the database: the token may be up to 24 hours old.
 */
@Component
@RequiredArgsConstructor
public class AccountAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository userRepository;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        User user = userRepository.findById(Long.valueOf(jwt.getSubject()))
                .filter(User::isEnabled)
                .orElseThrow(() -> new InvalidBearerTokenException("Account unavailable"));
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
    }
}
