package com.blinkstay.auth.serviceImpl;

import com.blinkstay.auth.entities.BlockedToken;
import com.blinkstay.auth.enums.RefreshOutcome;
import com.blinkstay.auth.repository.UserRepository;
import com.blinkstay.auth.scheduler.DeletedAccountPurgeJob;
import com.blinkstay.auth.service.AuthService;
import com.blinkstay.auth.service.BlockedTokenService;
import com.blinkstay.auth.service.RefreshSessionService;
import com.blinkstay.auth.service.RefreshSessionService.Rotation;
import com.blinkstay.auth.util.JWTUtil;
import com.blinkstay.common.exception.AccountBlockedException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {
    /**
     * Refresh cookie goes only to the auth endpoints (refresh, logout, logout-all).
     */
    static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    /**
     * ResponseCookie: a negative max age = no Max-Age attribute = the browser drops it on close.
     */
    private static final Duration SESSION_COOKIE = Duration.ofSeconds(-1); // BLINK-43

    @Value("${app.cookie.name}")
    private String authCookieName;

    @Value("${app.cookie.max-age}")
    private int cookieMaxAge;

    @Value("${app.cookie.secure}")
    private boolean cookieSecure;

    @Value("${app.cookie.same-site}")
    private String cookieSameSite;

    @Value("${app.refresh.cookie-name:BLINKSTAY_REFRESH}")
    private String refreshCookieName;

    @Value("${app.refresh.ttl-remember:P30D}") // BLINK-43: only "Keep me logged in" cookies get a Max-Age
    private Duration rememberTtl;

    private final AuthenticationManager authManager;

    private final JWTUtil jwtUtil;

    private final BlockedTokenService blockedTokenService;

    private final RefreshSessionService refreshSessions;

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private static final DateTimeFormatter RESTORE_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    @Override
    public void authUsernameAndPasswordService(String username, String password, boolean rememberMe,
                                               HttpServletResponse response) {
        // emails are stored lowercase, so "Naruto@Gmail.com" must still log in
        String email = username == null ? "" : username.trim().toLowerCase();

        try {
            Authentication authentication = authManager
                    .authenticate(new UsernamePasswordAuthenticationToken(email, password));

            // the principal's username is the user id (see CustomUserDetailsDaoService)
            UserDetails userDetails = (UserDetails) authentication.getPrincipal();
            String userIdStr = userDetails.getUsername();

            List<String> roles = authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                    .filter(auth -> !auth.startsWith("FACTOR_")).toList();

            log.info("Login successful for userId {} with roles {} (remember me: {})", userIdStr, roles, rememberMe);

            writeAuthCookie(jwtUtil.generateToken(userIdStr, roles), rememberMe, response); // BLINK-43
            writeRefreshCookie(refreshSessions.start(UUID.fromString(userIdStr), currentUserAgent(), rememberMe),
                    rememberMe, response); // BLINK-43
        } catch (DisabledException e) {
            // Spring checks "disabled" BEFORE the password, so only someone who knows the
            // password learns why the account cannot log in
            userRepository.findByEmail(email).filter(u -> passwordEncoder.matches(password, u.getPassword()))
                    .ifPresent(u -> {
                        if (u.getDeletedAt() != null) {
                            throw new ResponseStatusException(HttpStatus.FORBIDDEN, deletedAccountMessage(u.getDeletedAt()));
                        }
                        throw new AccountBlockedException(u.getBlockReason());
                    });
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        } catch (AuthenticationException e) {
            log.warn("Authentication failed for {}: {} - {}", email, e.getClass().getSimpleName(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
    }

    private String deletedAccountMessage(LocalDateTime deletedAt) {
        LocalDateTime lastDay = deletedAt.plusDays(DeletedAccountPurgeJob.RETENTION_DAYS);
        if (LocalDateTime.now().isBefore(lastDay)) {
            return "This account was deleted. Contact support before " + RESTORE_DAY.format(lastDay)
                    + " to restore it with all your details intact.";
        }
        return "This account was deleted. Contact support if you want it restored.";
    }

    @Override
    public RefreshOutcome refreshSession(HttpServletRequest request, HttpServletResponse response) {
        String raw = readCookie(request, refreshCookieName);
        if (raw == null || raw.isBlank()) {
            clearAuthCookie(response);
            return RefreshOutcome.REFRESH_MISSING;
        }

        Rotation rotation = refreshSessions.rotate(raw);
        switch (rotation.outcome()) {
            case REFRESHED -> {
                // BLINK-43: the new cookies keep the choice made at login
                writeAuthCookie(jwtUtil.generateToken(rotation.userId().toString(), rotation.roles()),
                        rotation.rememberMe(), response);
                writeRefreshCookie(rotation.newToken(), rotation.rememberMe(), response);
            }
            case ALREADY_ROTATED -> {
                // the other tab's response already set the new cookies: change nothing
            }
            default -> {
                clearAuthCookie(response);
                clearRefreshCookie(response);
            }
        }
        return rotation.outcome();
    }

    @Override
    public String logoutService(HttpServletRequest request, HttpServletResponse response) {
        // end this device's refresh session first, whatever state the access token is in
        refreshSessions.revoke(readCookie(request, refreshCookieName));
        clearRefreshCookie(response);

        String jwt = readCookie(request, authCookieName);

        if (jwt == null) {
            clearAuthCookie(response);
            return "No JWT found";
        }

        LocalDateTime expireAt;
        try {
            expireAt = jwtUtil.extractExpiry(jwt).toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
        } catch (JwtException | IllegalArgumentException e) {
            // expired or invalid: nothing left to revoke, just clear the cookie
            clearAuthCookie(response);
            return "Session already expired";
        }

        if (blockedTokenService.checkIfPresent(jwt)) {
            clearAuthCookie(response);
            return "Already logged out";
        }

        // the access token still has up to 15 minutes: block it so it dies now
        BlockedToken token = BlockedToken.builder().token(jwt).blockedAt(LocalDateTime.now()).expiresAt(expireAt)
                .build();
        blockedTokenService.blockToken(jwt, token);

        clearAuthCookie(response);
        return "Logout successful";
    }

    @Override
    public void logoutEverywhere(UUID userId, HttpServletRequest request, HttpServletResponse response) {
        refreshSessions.revokeAll(userId);
        logoutService(request, response);
    }

    @Override
    public void revokeAllSessions(UUID userId) {
        refreshSessions.revokeAll(userId);
    }

    @Override
    public void reissueSession(UserDetails userDetails, HttpServletResponse response) {
        UUID userId = UUID.fromString(userDetails.getUsername());
        refreshSessions.revokeAll(userId); // other devices lose their refresh tokens

        List<String> roles = userDetails.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(auth -> !auth.startsWith("FACTOR_")).toList();
        // BLINK-43: the refresh cookie (path /api/v1/auth) is not sent to the password endpoint, so the
        // device's earlier choice is unknown here; it restarts as "not ticked" (the safe default)
        writeAuthCookie(jwtUtil.generateToken(userDetails.getUsername(), roles), false, response);
        writeRefreshCookie(refreshSessions.start(userId, currentUserAgent(), false), false, response);
    }

    // ---------- cookies ----------

    private static String readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    // BLINK-43: ticked = persistent cookie, not ticked = session cookie
    private void writeAuthCookie(String jwt, boolean rememberMe, HttpServletResponse response) {
        addCookie(response, authCookieName, jwt, "/", rememberMe ? Duration.ofSeconds(cookieMaxAge) : SESSION_COOKIE);
    }

    private void clearAuthCookie(HttpServletResponse response) {
        addCookie(response, authCookieName, "", "/", Duration.ZERO);
    }

    // BLINK-43: ticked = 30-day cookie, not ticked = session cookie (the server's 12 h is the real limit)
    private void writeRefreshCookie(String token, boolean rememberMe, HttpServletResponse response) {
        addCookie(response, refreshCookieName, token, REFRESH_COOKIE_PATH, rememberMe ? rememberTtl : SESSION_COOKIE);
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        addCookie(response, refreshCookieName, "", REFRESH_COOKIE_PATH, Duration.ZERO);
    }

    private void addCookie(HttpServletResponse response, String name, String value, String path, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(name, value).httpOnly(true).secure(cookieSecure)
                .sameSite(cookieSameSite).path(path).maxAge(maxAge).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * Saved with the session so a future "your devices" page can list it.
     */
    private static String currentUserAgent() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest().getHeader(HttpHeaders.USER_AGENT);
        }
        return null;
    }
}