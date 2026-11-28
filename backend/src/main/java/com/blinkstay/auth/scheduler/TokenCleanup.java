package com.blinkstay.auth.scheduler;

import com.blinkstay.auth.repository.BlockedTokenRepositry;
import com.blinkstay.auth.service.RefreshSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@Slf4j
@RequiredArgsConstructor
public class TokenCleanup {

    private final BlockedTokenRepositry blockedTokenRepo;
    private final RefreshSessionService refreshSessions;

    // Revoked refresh rows are kept until they expire: reuse detection needs them
    // @Scheduled(fixedRate = 24 * 60 * 60 * 1000)
    @Scheduled(cron = "0 0 0 * * *")
    public void cleanExpiredTokens() {
        blockedTokenRepo.deleteByExpiresAtBefore(LocalDateTime.now());
        int purged = refreshSessions.purgeExpired();
        log.info("Expired tokens deleted; {} expired refresh sessions purged", purged);
    }
}
