package org.crochet.auth.service.impl;

import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.TokenException;
import org.crochet.auth.entity.RefreshToken;
import org.crochet.config.properties.AppProperties;
import org.crochet.auth.repository.RefreshTokenRepository;
import org.crochet.user.repository.UserRepository;
import org.crochet.auth.service.RefreshTokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
public class RefreshTokenServiceImpl implements RefreshTokenService {
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final AppProperties appProps;

    /**
     * Constructor for RefreshTokenServiceImpl
     *
     * @param refreshTokenRepository RefreshTokenRepository
     * @param userRepository         UserRepository
     * @param appProps               AppProperties
     */
    public RefreshTokenServiceImpl(RefreshTokenRepository refreshTokenRepository,
                                   UserRepository userRepository,
                                   AppProperties appProps) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.appProps = appProps;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefreshToken> findActiveToken(String userId) {
        return refreshTokenRepository.findFirstByUser_IdAndRevokedFalseAndExpiresAtAfterOrderByExpiresAtDesc(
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
        revokeAllRefreshTokens(user.getId());
        return refreshTokenRepository.save(refreshToken);
    }

    @Override
    @Transactional(noRollbackFor = TokenException.class)
    public RefreshToken rotateRefreshToken(String token) {
        var currentToken = refreshTokenRepository.findByTokenForUpdate(token)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.REFRESH_TOKEN_NOT_IN_DB.message(),
                        ResultCode.REFRESH_TOKEN_NOT_IN_DB.code()));
        var user = currentToken.getUser();

        if (currentToken.isRevoked()) {
            revokeAllRefreshTokens(user.getId());
            throw new TokenException(ResultCode.MSG_REFRESH_TOKEN_REUSED.message(),
                    ResultCode.MSG_REFRESH_TOKEN_REUSED.code());
        }
        if (!currentToken.getExpiresAt().isAfter(LocalDateTime.now())) {
            refreshTokenRepository.delete(currentToken);
            throw new TokenException(ResultCode.MSG_REFRESH_TOKEN_EXPIRED.message(),
                    ResultCode.MSG_REFRESH_TOKEN_EXPIRED.code());
        }

        currentToken.setRevoked(true);
        refreshTokenRepository.save(currentToken);
        var rotatedToken = RefreshToken.builder()
                .token(UUID.randomUUID().toString())
                .expiresAt(currentToken.getExpiresAt())
                .user(user)
                .build();
        return refreshTokenRepository.save(rotatedToken);
    }

    @Override
    @Transactional
    public void revokeRefreshToken(String token) {
        refreshTokenRepository.findByToken(token).ifPresent(refreshToken -> {
            refreshToken.setRevoked(true);
            refreshTokenRepository.save(refreshToken);
        });
    }

    @Override
    @Transactional
    public void revokeAllRefreshTokens(String userId) {
        var validRefreshTokens = refreshTokenRepository.findAllValidRefreshTokenByUserId(userId);
        validRefreshTokens.forEach(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });
    }

    /**
     * Delete expired and revoked refresh tokens
     */
    @Override
    @Transactional
    public void deleteExpiredRefreshTokens() {
        var refreshTokens = refreshTokenRepository.findAll()
                .stream()
                .filter(RefreshToken::isRevoked)
                .filter(token -> token.getExpiresAt().isBefore(LocalDateTime.now()))
                .toList();
        refreshTokenRepository.deleteAll(refreshTokens);
    }
}
