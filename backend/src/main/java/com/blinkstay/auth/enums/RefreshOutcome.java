package com.blinkstay.auth.enums;

/**
 * Result of POST /api/v1/auth/refresh. The name is sent to the frontend as "code".
 */
public enum RefreshOutcome {
    REFRESHED(true),
    /**
     * Another tab rotated this token a moment ago; its new cookies are already in the browser.
     */
    ALREADY_ROTATED(true),
    REFRESH_MISSING(false),
    REFRESH_INVALID(false),
    REFRESH_EXPIRED(false),
    /**
     * An already-rotated token came back: possible theft, every session of the user was revoked.
     */
    REFRESH_REUSED(false),
    ACCOUNT_BLOCKED(false),
    PASSWORD_CHANGED(false),
    USER_NOT_FOUND(false);

    private final boolean success;

    RefreshOutcome(boolean success) {
        this.success = success;
    }

    public boolean isSuccess() {
        return success;
    }
}
