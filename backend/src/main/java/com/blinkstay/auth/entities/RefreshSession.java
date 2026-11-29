package com.blinkstay.auth.entities;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/**
 * One refresh token. Rows from the same login share a familyId (one device). Each refresh
 * revokes the presented row and points it at its successor (replacedBy).
 * Only the SHA-256 hash of the token is stored, never the token itself.
 */
@Entity
@Table(name = "refresh_session", indexes = {
        @Index(name = "ix_refresh_session_user", columnList = "user_id"),
        @Index(name = "ix_refresh_session_family", columnList = "family_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshSession {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by")
    private UUID replacedBy;

    /**
     * "Keep me logged in" choosen at login; copied to every rotated successor. Null on rows from before BLINK-43 = false.
     */
    @Column(name = "remember_me")
    private Boolean rememberMe;
}
