package com.blinkstay.auth.serviceImpl;

import com.blinkstay.auth.entities.RefreshSession;
import com.blinkstay.auth.repository.RefreshSessionRepository;
import com.blinkstay.auth.security.AuthUser.AuthUser;
import com.blinkstay.auth.service.RefreshSessionService.Rotation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.blinkstay.auth.enums.RefreshOutcome.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshSessionServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");

    private static final Duration SHORT = Duration.ofHours(12); // "Keep me logged in" not ticked
    private static final Duration LONG = Duration.ofDays(30);   // ticked

    private static final Duration GRACE = Duration.ofSeconds(30);

    private final UUID userId = UUID.randomUUID();
    private final UUID familyId = UUID.randomUUID();

    @Mock
    private RefreshSessionRepository repo;
    @Mock
    private CustomUserDetailsDaoService users;

    private RefreshSessionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RefreshSessionServiceImpl(repo, users, SHORT, LONG, GRACE, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // ---------- helpers ----------

    /**
     * An active row for this raw token, created yesterday, found by its hash.
     */
    private RefreshSession stored(String raw) {
        RefreshSession s = RefreshSession.builder().id(UUID.randomUUID()).userId(userId).familyId(familyId)
                .tokenHash(RefreshSessionServiceImpl.hash(raw)).createdAt(NOW.minus(Duration.ofDays(1)))
                .expiresAt(NOW.plus(Duration.ofDays(13))).build();
        when(repo.findByTokenHash(s.getTokenHash())).thenReturn(Optional.of(s));
        return s;
    }

    private void user(boolean enabled, Instant passwordChangedAt) {
        when(users.loadAuthSnapshot(userId.toString())).thenReturn(new AuthUser(userId.toString(), "unused",
                enabled, List.of(new SimpleGrantedAuthority("USER")), passwordChangedAt));
    }

    private void saveAssignsId() {
        when(repo.save(any(RefreshSession.class))).thenAnswer(inv -> {
            RefreshSession s = inv.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });
    }

    private RefreshSession savedRow() {
        ArgumentCaptor<RefreshSession> captor = ArgumentCaptor.forClass(RefreshSession.class);
        verify(repo).save(captor.capture());
        return captor.getValue();
    }

    // ---------- start (login) ----------

    @Test
    void start_storesOnlyTheHash_inANewFamily() {
        saveAssignsId();

        String raw = service.start(userId, "Firefox", false);

        RefreshSession row = savedRow();
        assertThat(raw).hasSizeGreaterThanOrEqualTo(43); // 32 random bytes, base64url
        assertThat(row.getTokenHash()).isEqualTo(RefreshSessionServiceImpl.hash(raw)).isNotEqualTo(raw).hasSize(64);
        assertThat(row.getUserId()).isEqualTo(userId);
        assertThat(row.getFamilyId()).isNotNull();
        assertThat(row.getUserAgent()).isEqualTo("Firefox");
        assertThat(row.getExpiresAt()).isEqualTo(NOW.plus(SHORT));
        assertThat(row.getRememberMe()).isFalse();
        assertThat(row.getRevokedAt()).isNull();
    }

    @Test
    void start_twice_givesDifferentTokens() {
        saveAssignsId();
        assertThat(service.start(userId, null, false)).isNotEqualTo(service.start(userId, null, false));
    }

    // ---------- rotate (refresh) ----------

    @Test
    void rotate_validToken_revokesIt_andIssuesASuccessorInTheSameFamily() {
        RefreshSession old = stored("old-token");
        user(true, null);
        saveAssignsId();

        Rotation r = service.rotate("old-token");

        assertThat(r.outcome()).isEqualTo(REFRESHED);
        assertThat(r.userId()).isEqualTo(userId);
        assertThat(r.roles()).containsExactly("USER");
        assertThat(r.newToken()).isNotBlank().isNotEqualTo("old-token");

        RefreshSession next = savedRow();
        assertThat(next.getFamilyId()).isEqualTo(familyId);
        assertThat(next.getTokenHash()).isEqualTo(RefreshSessionServiceImpl.hash(r.newToken()));
        assertThat(next.getExpiresAt()).isEqualTo(NOW.plus(SHORT));
        assertThat(r.rememberMe()).isFalse();
        assertThat(old.getRevokedAt()).isEqualTo(NOW);
        assertThat(old.getReplacedBy()).isEqualTo(next.getId());
        verify(repo, never()).revokeAllForUser(any(), any());
    }

    @Test
    void rotate_unknownToken_isInvalid() {
        when(repo.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThat(service.rotate("made-up").outcome()).isEqualTo(REFRESH_INVALID);
        verify(repo, never()).save(any());
    }

    @Test
    void rotate_expiredToken_isExpired_andGetsRevoked() {
        RefreshSession old = stored("t");
        old.setExpiresAt(NOW.minusSeconds(1));

        assertThat(service.rotate("t").outcome()).isEqualTo(REFRESH_EXPIRED);
        assertThat(old.getRevokedAt()).isEqualTo(NOW);
        verifyNoInteractions(users);
    }

    @Test
    void rotate_reusedTokenAfterTheGrace_revokesEverySessionOfTheUser() {
        RefreshSession old = stored("t");
        old.setRevokedAt(NOW.minus(Duration.ofMinutes(5)));
        old.setReplacedBy(UUID.randomUUID());

        assertThat(service.rotate("t").outcome()).isEqualTo(REFRESH_REUSED);
        verify(repo).revokeAllForUser(userId, NOW);
        verify(repo, never()).save(any());
    }

    @Test
    void rotate_reusedTokenWithinTheGrace_isTwoTabs_notAnAttack() {
        RefreshSession old = stored("t");
        old.setRevokedAt(NOW.minusSeconds(5));
        old.setReplacedBy(UUID.randomUUID());

        assertThat(service.rotate("t").outcome()).isEqualTo(ALREADY_ROTATED);
        verify(repo, never()).revokeAllForUser(any(), any());
        verify(repo, never()).save(any());
    }

    @Test
    void rotate_loggedOutToken_isInvalid_andOtherDevicesStayLoggedIn() {
        RefreshSession old = stored("t");
        old.setRevokedAt(NOW.minus(Duration.ofHours(1))); // revoked by logout: no successor

        assertThat(service.rotate("t").outcome()).isEqualTo(REFRESH_INVALID);
        verify(repo, never()).revokeAllForUser(any(), any());
    }

    @Test
    void rotate_blockedUser_isRefused_andAllSessionsRevoked() {
        stored("t");
        user(false, null);

        assertThat(service.rotate("t").outcome()).isEqualTo(ACCOUNT_BLOCKED);
        verify(repo).revokeAllForUser(userId, NOW);
        verify(repo, never()).save(any());
    }

    @Test
    void rotate_passwordChangedAfterThisSessionStarted_isRefused() {
        stored("t"); // created a day ago
        user(true, NOW.minus(Duration.ofHours(1)));

        assertThat(service.rotate("t").outcome()).isEqualTo(PASSWORD_CHANGED);
        verify(repo).revokeAllForUser(userId, NOW);
    }

    @Test
    void rotate_deletedUser_isUserNotFound() {
        stored("t");
        when(users.loadAuthSnapshot(userId.toString())).thenThrow(new UsernameNotFoundException("gone"));

        assertThat(service.rotate("t").outcome()).isEqualTo(USER_NOT_FOUND);
        verify(repo).revokeAllForUser(userId, NOW);
    }

    // ---------- revoke (logout) ----------

    @Test
    void revoke_revokesTheWholeFamily() {
        stored("t");

        service.revoke("t");

        verify(repo).revokeFamily(familyId, NOW);
    }

    @Test
    void revoke_withoutACookie_doesNothing() {
        service.revoke(null);
        verifyNoInteractions(repo);
    }

    // ---------- remember me (BLINK-43) ----------

    @Test
    void start_ticked_lasts30Days_andIsRemembered() {
        saveAssignsId();

        service.start(userId, "Firefox", true);

        RefreshSession row = savedRow();
        assertThat(row.getRememberMe()).isTrue();
        assertThat(row.getExpiresAt()).isEqualTo(NOW.plus(LONG));
    }

    @Test
    void rotate_tickedSession_staysLong_onEveryRefresh() {
        RefreshSession old = stored("t");
        old.setRememberMe(true);
        user(true, null);
        saveAssignsId();

        Rotation r = service.rotate("t");
        assertThat(r.rememberMe()).isTrue();
        RefreshSession next = savedRow();
        assertThat(next.getRememberMe()).isTrue();
        assertThat(next.getExpiresAt()).isEqualTo(NOW.plus(LONG));
    }

    @Test
    void rotate_untickedSession_neverBecomesLong() {
        RefreshSession old = stored("t");
        old.setRememberMe(false);
        user(true, null);
        saveAssignsId();

        Rotation r = service.rotate("t");

        assertThat(r.rememberMe()).isFalse();
        RefreshSession next = savedRow();
        assertThat(next.getRememberMe()).isFalse();
        assertThat(next.getExpiresAt()).isEqualTo(NOW.plus(SHORT));
    }

    @Test
    void rotate_rowFromBeforeRememberMe_isTreatedAsUnticked() {
        stored("t");    // remember_me is null, like rows created by BLINK-15
        user(true, null);
        saveAssignsId();

        service.rotate("t");

        RefreshSession next = savedRow();
        assertThat(next.getRememberMe()).isFalse();
        assertThat(next.getExpiresAt()).isEqualTo(NOW.plus(SHORT));
    }
}