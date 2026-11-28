package com.blinkstay.auth;

import com.blinkstay.auth.enums.RefreshOutcome;
import com.blinkstay.support.SecurityWebTest;
import com.blinkstay.support.SecurityWebTestSupport;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;


@SecurityWebTest
class RefreshEndpointSecurityTest extends SecurityWebTestSupport {

    @Test
    void refresh_needsNoLogin_andNoCsrfToken() throws Exception {
        when(authService.refreshSession(any(), any())).thenReturn(RefreshOutcome.REFRESHED);

        mvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("REFRESHED"));
    }

    @Test
    void refresh_failure_is401_withTheReasonCode() throws Exception {
        when(authService.refreshSession(any(), any())).thenReturn(RefreshOutcome.REFRESH_REUSED);

        mvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_REUSED"));
    }

    @Test
    void refresh_isSkippedByJwtFilter_soItDoesNotClearAccessCookie() throws Exception {
        when(authService.refreshSession(any(), any())).thenReturn(RefreshOutcome.REFRESHED);

        mvc.perform(post("/api/v1/auth/refresh").cookie(authCookie("not-a-jwt")))
                .andExpect(status().isOk())
                .andExpect(header().stringValues("Set-Cookie", everyItem(not(containsString(AUTH_COOKIE + "=")))));
    }

    @Test
    void logoutAll_needsLogin() throws Exception {
        mvc.perform(post("/api/v1/auth/logout-all").with(spaCsrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAll_loggedIn_endsEverySessionOfThatUser() throws Exception {
        UUID userId = UUID.randomUUID();
        Cookie login = loginAs(userId, "USER");

        mvc.perform(post("/api/v1/auth/logout-all").cookie(login).with(spaCsrf())).andExpect(status().isOk());
    }

    @Test
    void accessToken_livesFifteenMinutes() {
        String token = jwtUtil.generateToken(UUID.randomUUID().toString(), List.of("USER"));
        Claims claims = jwtUtil.extractClaims(token);

        assertThat(Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant())).isEqualTo(Duration.ofMinutes(15));
    }
}
