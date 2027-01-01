package com.medicare.backend.security;

import com.medicare.backend.config.AppProperties;
import com.medicare.backend.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** Issues signed JWTs. The subject is the user id. The "role" claim is informative: access uses the role in the database. */
@Service
@RequiredArgsConstructor
public class TokenService {

    static final String VERSION_CLAIM = "ver";

    private final JwtEncoder jwtEncoder;
    private final AppProperties properties;

    public String generate(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("medicare-ai")
                .issuedAt(now)
                .expiresAt(now.plus(properties.jwt().expiration()))
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .claim(VERSION_CLAIM, user.getTokenVersion())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
