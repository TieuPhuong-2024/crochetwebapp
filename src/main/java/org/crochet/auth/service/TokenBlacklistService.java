package org.crochet.auth.service;

public interface TokenBlacklistService {
    void addTokenToBlacklist(String token);

    boolean isTokenBlacklisted(String token);

    int deleteExpiredBlacklistedTokens();
}
