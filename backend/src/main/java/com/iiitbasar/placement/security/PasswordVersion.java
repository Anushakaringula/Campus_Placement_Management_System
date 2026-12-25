package com.iiitbasar.placement.security;

import com.iiitbasar.placement.repository.UserRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

/**
 * Ends every session of a user when their password changes.
 *
 * Each JWT carries a fingerprint of the password hash it was issued for. On every request the
 * fingerprint must match the current hash, so changing the password makes older JWTs invalid.
 * This costs one primary key lookup per request.
 *
 * The fingerprint is an HMAC with the server's secret key, because anyone can read a JWT's contents.
 */
@Component
public class PasswordVersion implements OAuth2TokenValidator<Jwt> {

    static final String CLAIM = "password_version";

    private static final OAuth2TokenValidatorResult INVALID = OAuth2TokenValidatorResult.failure(
        new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "The session is no longer valid", null));

    private final SecretKey secretKey;
    private final UserRepository userRepository;

    public PasswordVersion(SecretKey secretKey, UserRepository userRepository) {
        this.secretKey = secretKey;
        this.userRepository = userRepository;
    }

    String of(String passwordHash) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(secretKey);
            byte[] fingerprint = mac.doFinal(
                ("password-version:" + passwordHash).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(fingerprint);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        return userRepository.findPasswordHash(Long.valueOf(jwt.getSubject()))
            .filter(hash -> of(hash).equals(jwt.getClaimAsString(CLAIM)))
            .map(hash -> OAuth2TokenValidatorResult.success())
            .orElse(INVALID);
    }
}
