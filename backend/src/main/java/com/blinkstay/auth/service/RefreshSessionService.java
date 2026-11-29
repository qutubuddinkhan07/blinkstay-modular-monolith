package com.blinkstay.auth.service;

import com.blinkstay.auth.enums.RefreshOutcome;

import java.util.List;
import java.util.UUID;

public interface RefreshSessionService {

    /**
     * Login: opens a new family and returns the raw token for the cookie.
     */
    String start(UUID userId, String userAgent, boolean rememberMe);

    /**
     * Refresh: checks the token and, if valid, replaces it with a new one (same rememberMe choice).
     */
    Rotation rotate(String rawToken);

    /**
     * Logout on this device: revokes the token's family. Null-safe.
     */
    void revoke(String rawToken);

    /**
     * Logout everywhere / password change / account deleted.
     */
    void revokeAll(UUID userId);

    int purgeExpired();

    record Rotation(RefreshOutcome outcome, UUID userId, List<String> roles, String newToken, boolean rememberMe) {
        public static Rotation failed(RefreshOutcome outcome, UUID userId) {
            return new Rotation(outcome, userId, List.of(), null, false);
        }
    }
}