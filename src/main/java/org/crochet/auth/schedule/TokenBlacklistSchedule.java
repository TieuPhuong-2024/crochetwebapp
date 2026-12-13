package org.crochet.auth.schedule;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.crochet.auth.service.TokenBlacklistService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TokenBlacklistSchedule {

    private final TokenBlacklistService tokenBlacklistService;

    /**
     * Schedule to delete expired blacklisted access tokens
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void deleteExpiredBlacklistedTokens() {
        log.info("Starting daily cleanup of expired blacklisted tokens");
        int deleted = tokenBlacklistService.deleteExpiredBlacklistedTokens();
        log.info("Completed cleanup of expired blacklisted tokens, deleted={}", deleted);
    }
}
