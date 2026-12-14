package com.foodwaste.foodwaste.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;

@Service
public class AuthTokenService {

    public record AuthenticatedUser(String role, Long userId, String email) {
    }

    private static final long TOKEN_TTL_SECONDS = 7L * 24L * 3600L;
    private final byte[] secretBytes;

    public AuthTokenService(
            @Value("${foodsync.auth.secret:FoodSync-Delivery-Auth-Secret-Key-2026}") String secret) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String generateToken(String role, Long userId, String email) {
        if (role == null || userId == null || email == null) {
            throw new IllegalArgumentException("Role, userId, and email are required to generate token");
        }
        String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        long expiresAt = Instant.now().getEpochSecond() + TOKEN_TTL_SECONDS;
        String encodedEmail = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(normalizedEmail.getBytes(StandardCharsets.UTF_8));
        String payload = normalizedRole + "|" + userId + "|" + expiresAt + "|" + encodedEmail;
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = sign(encodedPayload);
        return encodedPayload + "." + signature;
    }

    public AuthenticatedUser requireAuth(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication token required. Please sign in again."
            );
        }
        String token = authorizationHeader.substring(7).trim();
        return verifyToken(token);
    }

    public AuthenticatedUser verifyToken(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 2) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authentication token.");
            }
            String expectedSig = sign(parts[0]);
            if (!MessageDigest.isEqual(
                    expectedSig.getBytes(StandardCharsets.UTF_8),
                    parts[1].getBytes(StandardCharsets.UTF_8))) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authentication signature.");
            }
            String payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String[] fields = payload.split("\\|", 4);
            if (fields.length != 4) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Malformed authentication token.");
            }
            String role = fields[0];
            Long userId = Long.parseLong(fields[1]);
            long expiresAt = Long.parseLong(fields[2]);
            if (Instant.now().getEpochSecond() > expiresAt) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired. Please sign in again.");
            }
            String email = new String(Base64.getUrlDecoder().decode(fields[3]), StandardCharsets.UTF_8);
            return new AuthenticatedUser(role, userId, email);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authentication token.");
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign token", e);
        }
    }
}
