package org.crochet.service.impl;

import io.hypersistence.tsid.TSID;
import org.crochet.properties.AppProperties;
import org.crochet.repository.TokenBlacklistRepo;
import org.crochet.service.TokenBlacklistService;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;

@Service
public class TokenBlacklistServiceImpl implements TokenBlacklistService {
    private final TokenBlacklistRepo tokenBlacklistRepo;
    private final AuditorAware<String> auditorAware;
    private final AppProperties appProperties;

    /**
     * Constructor
     *
     * @param tokenBlacklistRepo TokenBlacklistRepo
     * @param auditorAware       AuditorAware
     * @param appProperties      AppProperties
     */
    public TokenBlacklistServiceImpl(TokenBlacklistRepo tokenBlacklistRepo,
                                     AuditorAware<String> auditorAware,
                                     AppProperties appProperties) {
        this.tokenBlacklistRepo = tokenBlacklistRepo;
        this.auditorAware = auditorAware;
        this.appProperties = appProperties;
    }

    /**
     * Add a token to the blacklist idempotently
     *
     * @param token String
     */
    @Transactional
    @Override
    public void addTokenToBlacklist(String token) {
        if (!StringUtils.hasText(token)) {
            return;
        }
        var id = TSID.Factory.getTsid().toString();
        var now = LocalDateTime.now();
        var actor = auditorAware.getCurrentAuditor().orElse(null);
        tokenBlacklistRepo.insertIfAbsent(id, token, now, actor);
    }

    /**
     * Check if a token is blacklisted
     *
     * @param token String
     * @return boolean
     */
    @Override
    public boolean isTokenBlacklisted(String token) {
        return tokenBlacklistRepo.findByToken(token).isPresent();
    }

    /**
     * Delete blacklisted tokens whose JWT lifetime has already expired
     *
     * @return number of deleted entries
     */
    @Transactional
    @Override
    public int deleteExpiredBlacklistedTokens() {
        var cutoff = LocalDateTime.now()
                .minus(Duration.ofMillis(appProperties.getAuth().getTokenExpirationMs()))
                .minusHours(1);
        return tokenBlacklistRepo.deleteByBlacklistedAtBefore(cutoff);
    }
}
