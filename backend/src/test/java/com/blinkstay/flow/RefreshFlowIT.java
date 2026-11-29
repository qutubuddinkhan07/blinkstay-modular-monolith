package com.blinkstay.flow;

import com.blinkstay.auth.entities.RefreshSession;
import com.blinkstay.auth.entities.User;
import com.blinkstay.auth.enums.UserRole;
import com.blinkstay.auth.repository.RefreshSessionRepository;
import com.blinkstay.support.FlowTestSupport;
import com.blinkstay.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real login, refresh and logout against Postgres. The test profile sets the reuse grace to 0.
 */
@IntegrationTest
class RefreshFlowIT extends FlowTestSupport {

    private static final String REFRESH_COOKIE = "BLINKSTAY_REFRESH";
    private static final String PASSWORD = "Refresh-Test-123";

    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private RefreshSessionRepository refreshRepo;

    private User userWhoCanLogIn() {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        return userRepo.save(User.builder().username("refresh-" + tag).email(tag + "@refresh.test")
                .password(passwordEncoder.encode(PASSWORD)).roles(new HashSet<>(Set.of(UserRole.USER)))
                .isActive(true).build());
    }

    private MvcResult login(User user) throws Exception {
        return login(user, null);   // no rememberMe field at all
    }

    private MvcResult login(User user, Boolean rememberMe) throws Exception {
        String flag = rememberMe == null ? "" : ",\"rememberMe\":" + rememberMe;
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"%s}".formatted(user.getEmail(), PASSWORD, flag)))
                .andExpect(status().isOk()).andReturn();
    }

    /**
     * The user's one active (not revoked) session row.
     */
    private RefreshSession activeSessionOf(User user) {
        List<RefreshSession> rows = refreshRepo.findAll().stream()
                .filter(s -> s.getUserId().equals(user.getId()) && s.getRevokedAt() == null).toList();

        assertThat(rows).hasSize(1);
        return rows.get(0);
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, refreshToken)));
    }

    private static String setCookie(MvcResult result, String name) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(h -> h.startsWith(name + "=")).reduce((first, last) -> last)
                .orElseThrow(() -> new AssertionError("No Set-Cookie for " + name));
    }

    private static String cookieValue(MvcResult result, String name) {
        String header = setCookie(result, name);
        int end = header.indexOf(';');
        return header.substring(name.length() + 1, end < 0 ? header.length() : end);
    }

    @Test
    void login_setsTheAccessCookie_andARefreshCookieOnlyForAuthPaths() throws Exception {
        MvcResult result = login(userWhoCanLogIn());

        assertThat(cookieValue(result, AUTH_COOKIE)).isNotBlank();
        assertThat(setCookie(result, REFRESH_COOKIE)).contains("Path=/api/v1/auth").contains("HttpOnly");
    }

    @Test
    void refresh_rotatesTheToken_andTheNewAccessCookieWorks() throws Exception {
        String first = cookieValue(login(userWhoCanLogIn()), REFRESH_COOKIE);

        MvcResult refreshed = refresh(first).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("REFRESHED")).andReturn();

        assertThat(cookieValue(refreshed, REFRESH_COOKIE)).isNotEqualTo(first);
        mvc.perform(get("/api/v2/user/me").cookie(new Cookie(AUTH_COOKIE, cookieValue(refreshed, AUTH_COOKIE))))
                .andExpect(status().isOk());
    }

    @Test
    void reusingAnOldRefreshToken_endsEverySession() throws Exception {
        String first = cookieValue(login(userWhoCanLogIn()), REFRESH_COOKIE);
        String second = cookieValue(refresh(first).andExpect(status().isOk()).andReturn(), REFRESH_COOKIE);

        refresh(first).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_REUSED"));
        refresh(second).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
    }

    @Test
    void logout_endsTheRefreshSession() throws Exception {
        MvcResult loggedIn = login(userWhoCanLogIn());
        String refreshToken = cookieValue(loggedIn, REFRESH_COOKIE);

        mvc.perform(post("/api/v1/auth/logout").cookie(new Cookie(AUTH_COOKIE, cookieValue(loggedIn, AUTH_COOKIE)),
                new Cookie(REFRESH_COOKIE, refreshToken))).andExpect(status().isOk());

        refresh(refreshToken).andExpect(status().isUnauthorized());
    }

    // ---------- remember me (BLINK-43) ----------

    @Test
    void unticked_givesSessionCookies_andA12HourSession() throws Exception {
        User user = userWhoCanLogIn();
        MvcResult result = login(user, false);

        assertThat(setCookie(result, REFRESH_COOKIE)).doesNotContain("Max-Age");
        assertThat(setCookie(result, AUTH_COOKIE)).doesNotContain("Max-Age");
        RefreshSession row = activeSessionOf(user);
        assertThat(row.getRememberMe()).isFalse();
        assertThat(row.getExpiresAt()).isCloseTo(Instant.now().plus(Duration.ofHours(12)), within(1,
                ChronoUnit.MINUTES));
    }

    @Test
    void loginWithoutTheField_behaveAsUnticked() throws Exception {
        User user = userWhoCanLogIn();
        MvcResult result = login(user);

        assertThat(setCookie(result, REFRESH_COOKIE)).doesNotContain("Max-Age");
        assertThat(activeSessionOf(user).getExpiresAt())
                .isCloseTo(Instant.now().plus(Duration.ofHours(12)), within(1, ChronoUnit.MINUTES));
    }

    @Test
    void ticked_givesPersistentCookie_andA30DaySession() throws Exception {
        User user = userWhoCanLogIn();
        MvcResult result = login(user, true);

        assertThat(setCookie(result, REFRESH_COOKIE)).contains("Max-Age=2592000");
        assertThat(setCookie(result, AUTH_COOKIE)).contains("Max-Age=86400");
        RefreshSession row = activeSessionOf(user);
        assertThat(row.getRememberMe()).isTrue();
        assertThat(row.getExpiresAt()).isCloseTo(Instant.now().plus(Duration.ofDays(30)), within(1, ChronoUnit.MINUTES));
    }

    @Test
    void refresh_keepTheTickedChoice() throws Exception {
        User user = userWhoCanLogIn();
        String token = cookieValue(login(user, true), REFRESH_COOKIE);

        MvcResult refreshed = refresh(token).andExpect(status().isOk()).andReturn();

        assertThat(setCookie(refreshed, REFRESH_COOKIE)).contains("Max-Age=2592000");
        assertThat(activeSessionOf(user).getRememberMe()).isTrue();
    }

    @Test
    void refresh_keepsTheUntickedChoice() throws Exception {
        User user = userWhoCanLogIn();
        String token = cookieValue(login(user, false), REFRESH_COOKIE);

        MvcResult refreshed = refresh(token).andExpect(status().isOk()).andReturn();

        assertThat(setCookie(refreshed, REFRESH_COOKIE)).doesNotContain("Max-Age");
        assertThat(activeSessionOf(user).getRememberMe()).isFalse();
    }
}