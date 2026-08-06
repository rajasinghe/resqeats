package com.ffms.resqeats.task;

import com.ffms.resqeats.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Task to purge expired refresh tokens.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TokensPurgeTask {

    private final RefreshTokenRepository refreshTokenRepository;

    /**
     * Purge expired refresh tokens.
     * Runs daily at 2 AM.
     */
    @Scheduled(cron = "0 0 2 * * ?")
    @Transactional
    public void purgeExpiredRefreshTokens() {
        LocalDateTime now = LocalDateTime.now();
        int deleted = refreshTokenRepository.deleteAllExpiredBefore(now);
        if (deleted > 0) {
            log.info("Purged {} expired refresh tokens", deleted);
        }
    }
}
