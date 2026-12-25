package com.iiitbasar.placement.security;

import com.iiitbasar.placement.entity.User;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final PasswordVersion passwordVersion;
    private final long expirationMs;

    public JwtService(
            JwtEncoder jwtEncoder,
            PasswordVersion passwordVersion,
            @Value("${app.jwt.expiration-ms}") long expirationMs) {

        this.jwtEncoder = jwtEncoder;
        this.passwordVersion = passwordVersion;
        this.expirationMs = expirationMs;
    }

    public String generateToken(User user) {

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("campus-placement")
                .issuedAt(now)
                .expiresAt(now.plusMillis(expirationMs))
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .claim(PasswordVersion.CLAIM, passwordVersion.of(user.getPassword()))
                .build();

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }
}