package com.blinkstay.auth.service;

import com.blinkstay.auth.enums.RefreshOutcome;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.UUID;

public interface AuthService {
    void authUsernameAndPasswordService(String username, String password, boolean rememberMe,
                                        HttpServletResponse response);

    String logoutService(HttpServletRequest request, HttpServletResponse response);

    /**
     * After a password change: ends every session, then logs this device in again.
     */
    void reissueSession(UserDetails userDetails, HttpServletResponse response);

    RefreshOutcome refreshSession(HttpServletRequest request, HttpServletResponse response);

    void logoutEverywhere(UUID userId, HttpServletRequest request, HttpServletResponse response);

    void revokeAllSessions(UUID userId);
}
