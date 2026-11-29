package com.blinkstay.auth.serviceImpl;

import com.blinkstay.auth.entities.RefreshSession;
import com.blinkstay.auth.repository.RefreshSessionRepository;
import com.blinkstay.auth.security.AuthUser.AuthUser;
import com.blinkstay.auth.service.RefreshSessionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static com.blinkstay.auth.enums.RefreshOutcome.*;

/**
 * Failures are RETURNED, not thrown: an exception would roll back the transaction and undo
 * the "revoke every session" that reuse detection just did.
 */
@Service
@Slf4j
public class RefreshSessionServiceImpl implements RefreshSessionService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshSessionRepository repo;
    private final CustomUserDetailsDaoService users;
    private final Duration shortTtl;    // not ticked: idle limit
    private final Duration rememberTtl; // ticked: idle limit
    private final Duration reuseGrace;
    private final Clock clock;

    @Autowired
    public RefreshSessionServiceImpl(RefreshSessionRepository repo, CustomUserDetailsDaoService users,
                                     @Value("${app.refresh.ttl-short:P12H}") Duration shortTtl, @Value("${app.refresh" +
                    ".ttl-remember:P30D}") Duration rememberTtl,
                                     @Value("${app.refresh.reuse-grace:PT30S}") Duration reuseGrace) {
        this(repo, users, shortTtl, rememberTtl, reuseGrace, Clock.systemUTC());
    }

    /**
     * Tests pass a fixed clock.
     */
    RefreshSessionServiceImpl(RefreshSessionRepository repo, CustomUserDetailsDaoService users, Duration shortTtl,
                              Duration rememberTtl,
                              Duration reuseGrace, Clock clock) {
        this.repo = repo;
        this.users = users;
        this.shortTtl = shortTtl;
        this.rememberTtl = rememberTtl;
        this.reuseGrace = reuseGrace;
        this.clock = clock;
    }

    @Override
    @Transactional
    public String start(UUID userId, String userAgent, boolean rememberMe) {
        Instant now = clock.instant();
        String raw = newRawToken();
        repo.save(RefreshSession.builder().userId(userId).familyId(UUID.randomUUID()).tokenHash(hash(raw))
                .userAgent(trim(userAgent)).rememberMe(rememberMe).createdAt(now).lastUsedAt(now).expiresAt(now.plus(ttlFor(rememberMe))).build());
        return raw;
    }

    @Override
    @Transactional
    public Rotation rotate(String rawToken) {
        Instant now = clock.instant();
        RefreshSession current = repo.findByTokenHash(hash(rawToken)).orElse(null);
        if (current == null) {
            return Rotation.failed(REFRESH_INVALID, null);
        }
        UUID userId = current.getUserId();

        if (current.getRevokedAt() != null) {
            if (current.getReplacedBy() == null) {
                return Rotation.failed(REFRESH_INVALID, userId); // logged out or revoked
            }
            if (current.getRevokedAt().isAfter(now.minus(reuseGrace))) {
                return Rotation.failed(ALREADY_ROTATED, userId); // two tabs refreshed together
            }
            log.warn("Refresh token reuse for user {} (family {}): revoking all sessions", userId,
                    current.getFamilyId());
            repo.revokeAllForUser(userId, now);
            return Rotation.failed(REFRESH_REUSED, userId);
        }

        if (!current.getExpiresAt().isAfter(now)) {
            current.setRevokedAt(now);
            return Rotation.failed(REFRESH_EXPIRED, userId);
        }

        UserDetails user;
        try {
            user = users.loadAuthSnapshot(userId.toString());
        } catch (UsernameNotFoundException e) {
            repo.revokeAllForUser(userId, now);
            return Rotation.failed(USER_NOT_FOUND, userId);
        }
        if (!user.isEnabled()) {
            repo.revokeAllForUser(userId, now);
            return Rotation.failed(ACCOUNT_BLOCKED, userId);
        }
        Instant changedAt = user instanceof AuthUser a ? a.getPasswordChangedAt() : null;
        if (changedAt != null && changedAt.isAfter(current.getCreatedAt())) {
            repo.revokeAllForUser(userId, now);
            return Rotation.failed(PASSWORD_CHANGED, userId);
        }

        boolean remember = Boolean.TRUE.equals(current.getRememberMe());    // null (old rows) = not ticked
        String raw = newRawToken();
        RefreshSession next = repo.save(RefreshSession.builder().userId(userId).familyId(current.getFamilyId())
                .tokenHash(hash(raw)).userAgent(current.getUserAgent()).rememberMe(remember).createdAt(now).lastUsedAt(now)
                .expiresAt(now.plus(ttlFor(remember))).build());

        current.setRevokedAt(now);
        current.setLastUsedAt(now);
        current.setReplacedBy(next.getId());

        List<String> roles = user.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(role -> !role.startsWith("FACTOR_")).toList();
        return new Rotation(REFRESHED, userId, roles, raw, remember);
    }

    private Duration ttlFor(boolean rememberMe) {
        return rememberMe ? rememberTtl : shortTtl;
    }

    @Override
    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        repo.findByTokenHash(hash(rawToken)).ifPresent(s -> repo.revokeFamily(s.getFamilyId(), clock.instant()));
    }

    @Override
    @Transactional
    public void revokeAll(UUID userId) {
        repo.revokeAllForUser(userId, clock.instant());
    }

    @Override
    @Transactional
    public int purgeExpired() {
        return repo.deleteExpired(clock.instant());
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static String newRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String trim(String userAgent) {
        return userAgent == null || userAgent.length() <= 255 ? userAgent : userAgent.substring(0, 255);
    }
}