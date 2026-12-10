package org.crochet.auth.service.impl;

import io.hypersistence.tsid.TSID;
import org.crochet.config.properties.AppProperties;
import org.crochet.auth.repository.TokenBlacklistRepository;
import org.crochet.auth.service.TokenBlacklistService;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;

@Service
public class TokenBlacklistServiceImpl implements TokenBlacklistService {
    private final TokenBlacklistRepository tokenBlacklistRepository;
    private final AuditorAware<String> auditorAware;
    private final AppProperties appProperties;

    /**
     * Constructor
     *
     * @param tokenBlacklistRepository TokenBlacklistRepository
     * @param auditorAware             AuditorAware
     * @param appProperties            AppProperties
     */
    public TokenBlacklistServiceImpl(TokenBlacklistRepository tokenBlacklistRepository,
                                     AuditorAware<String> auditorAware,
                                     AppProperties appProperties) {
        this.tokenBlacklistRepository = tokenBlacklistRepository;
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
        tokenBlacklistRepository.insertIfAbsent(id, token, now, actor);
    }

    /**
     * Check if a token is blacklisted
     *
     * @param token String
     * @return boolean
     */
    @Override
    public boolean isTokenBlacklisted(String token) {
        return tokenBlacklistRepository.findByToken(token).isPresent();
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
        return tokenBlacklistRepository.deleteByBlacklistedAtBefore(cutoff);
    }
}
