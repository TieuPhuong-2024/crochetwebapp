package org.crochet.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Ticker;
import org.crochet.enums.ResultCode;
import org.crochet.exception.ResourceNotFoundException;
import org.crochet.exception.TokenException;
import org.crochet.model.RefreshToken;
import org.crochet.properties.AppProperties;
import org.crochet.repository.RefreshTokenRepo;
import org.crochet.repository.UserRepository;
import org.crochet.service.RefreshTokenService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class RefreshTokenServiceImpl implements RefreshTokenService {
    private static final long DEFAULT_ROTATION_GRACE_MS = 30_000L;
    private static final int MAX_GRACE_CACHE_SIZE = 10_000;
    private static final int MAX_ROTATION_CHAIN_HOPS = 5;

    private final RefreshTokenRepo refreshTokenRepo;
    private final UserRepository userRepository;
    private final AppProperties appProps;
    private final Cache<String, String> rotatedTokenGraceCache;

    /**
     * Constructor for RefreshTokenServiceImpl
     *
     * @param refreshTokenRepo RefreshTokenRepo
     * @param userRepository    UserRepository
     * @param appProps         AppProperties
     */
    @Autowired
    public RefreshTokenServiceImpl(RefreshTokenRepo refreshTokenRepo,
                                   UserRepository userRepository,
                                   AppProperties appProps) {
        this(refreshTokenRepo, userRepository, appProps, Ticker.systemTicker());
    }

    RefreshTokenServiceImpl(RefreshTokenRepo refreshTokenRepo,
                            UserRepository userRepository,
                            AppProperties appProps,
                            Ticker ticker) {
        this.refreshTokenRepo = refreshTokenRepo;
        this.userRepository = userRepository;
        this.appProps = appProps;
        Ticker effectiveTicker = ticker != null ? ticker : Ticker.systemTicker();
        this.rotatedTokenGraceCache = Caffeine.newBuilder()
                .maximumSize(MAX_GRACE_CACHE_SIZE)
                .ticker(effectiveTicker)
                .expireAfter(new Expiry<String, String>() {
                    @Override
                    public long expireAfterCreate(String key, String value, long currentTime) {
                        return resolveRotationGraceNanos();
                    }

                    @Override
                    public long expireAfterUpdate(String key, String value, long currentTime, long currentDuration) {
                        return resolveRotationGraceNanos();
                    }

                    @Override
                    public long expireAfterRead(String key, String value, long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                })
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefreshToken> findActiveToken(String userId) {
        return refreshTokenRepo.findFirstByUser_IdAndRevokedFalseAndExpiresAtAfterOrderByCreatedDateDescIdDesc(
                userId,
                LocalDateTime.now());
    }

    @Override
    @Transactional
    public RefreshToken ensureActiveRefreshToken(String userId) {
        return findActiveToken(userId).orElseGet(() -> createRefreshToken(userId));
    }

    @Override
    @Transactional
    public RefreshToken createRefreshToken(String username) {
        return createRefreshToken(username, false);
    }

    @Override
    @Transactional
    public RefreshToken createRefreshToken(String username, boolean rememberMe) {
        var user = userRepository.findById(username)
                .orElseThrow(() -> new ResourceNotFoundException(ResultCode.MSG_USER_NOT_FOUND_WITH_EMAIL.message(),
                        ResultCode.MSG_USER_NOT_FOUND_WITH_EMAIL.code()));
        LocalDateTime now = LocalDateTime.now();
        long expirationMs = rememberMe
                ? appProps.getAuth().getRefreshTokenRememberMeExpirationMs()
                : appProps.getAuth().getRefreshTokenExpirationMs();
        var expiryDate = now.plus(expirationMs, ChronoUnit.MILLIS);
        var refreshToken = RefreshToken.builder()
                .token(UUID.randomUUID().toString())
                .expiresAt(expiryDate)
                .user(user)
                .build();
        return refreshTokenRepo.save(refreshToken);
    }

    @Override
    @Transactional(noRollbackFor = TokenException.class)
    public RefreshToken rotateRefreshToken(String token) {
        var currentToken = refreshTokenRepo.findByTokenForUpdate(token)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.REFRESH_TOKEN_NOT_IN_DB.message(),
                        ResultCode.REFRESH_TOKEN_NOT_IN_DB.code()));
        var user = currentToken.getUser();
        LocalDateTime now = LocalDateTime.now();

        if (currentToken.isRevoked()) {
            var graceReplacement = resolveActiveGraceReplacement(token, now);
            if (graceReplacement.isPresent()) {
                return graceReplacement.get();
            }
            revokeAllRefreshTokens(user.getId());
            throw new TokenException(ResultCode.MSG_REFRESH_TOKEN_REUSED.message(),
                    ResultCode.MSG_REFRESH_TOKEN_REUSED.code());
        }
        if (!currentToken.getExpiresAt().isAfter(now)) {
            rotatedTokenGraceCache.invalidate(token);
            refreshTokenRepo.delete(currentToken);
            throw new TokenException(ResultCode.MSG_REFRESH_TOKEN_EXPIRED.message(),
                    ResultCode.MSG_REFRESH_TOKEN_EXPIRED.code());
        }

        currentToken.setRevoked(true);
        refreshTokenRepo.save(currentToken);
        var rotatedToken = RefreshToken.builder()
                .token(UUID.randomUUID().toString())
                .expiresAt(currentToken.getExpiresAt())
                .user(user)
                .build();
        var savedToken = refreshTokenRepo.save(rotatedToken);
        rotatedTokenGraceCache.put(token, savedToken.getToken());
        return savedToken;
    }

    private Optional<RefreshToken> resolveActiveGraceReplacement(String oldToken, LocalDateTime now) {
        String candidate = rotatedTokenGraceCache.getIfPresent(oldToken);
        if (candidate == null) {
            return Optional.empty();
        }
        Set<String> visited = new HashSet<>();
        visited.add(oldToken);
        String latestToken = candidate;
        for (int hop = 0; hop < MAX_ROTATION_CHAIN_HOPS; hop++) {
            if (!visited.add(latestToken)) {
                break;
            }
            String nextToken = rotatedTokenGraceCache.getIfPresent(latestToken);
            if (nextToken == null) {
                break;
            }
            latestToken = nextToken;
        }
        return refreshTokenRepo.findByToken(latestToken)
                .filter(replacement -> !replacement.isRevoked())
                .filter(replacement -> replacement.getExpiresAt().isAfter(now));
    }

    private long resolveRotationGraceNanos() {
        long graceMs = appProps != null
                && appProps.getAuth() != null
                && appProps.getAuth().getRefreshTokenRotationGraceMs() > 0
                ? appProps.getAuth().getRefreshTokenRotationGraceMs()
                : DEFAULT_ROTATION_GRACE_MS;
        return TimeUnit.MILLISECONDS.toNanos(graceMs);
    }

    @Override
    @Transactional
    public void revokeRefreshToken(String token) {
        rotatedTokenGraceCache.invalidate(token);
        refreshTokenRepo.findByToken(token).ifPresent(refreshToken -> {
            refreshToken.setRevoked(true);
            refreshTokenRepo.save(refreshToken);
        });
    }

    @Override
    @Transactional
    public void revokeAllRefreshTokens(String userId) {
        var validRefreshTokens = refreshTokenRepo.findAllValidRefreshTokenByUserId(userId);
        validRefreshTokens.forEach(token -> {
            token.setRevoked(true);
            refreshTokenRepo.save(token);
        });
    }

    /**
     * Delete expired and revoked refresh tokens
     */
    @Override
    @Transactional
    public void deleteExpiredRefreshTokens() {
        var refreshTokens = refreshTokenRepo.findAll()
                .stream()
                .filter(RefreshToken::isRevoked)
                .filter(token -> token.getExpiresAt().isBefore(LocalDateTime.now()))
                .toList();
        refreshTokenRepo.deleteAll(refreshTokens);
    }
}
