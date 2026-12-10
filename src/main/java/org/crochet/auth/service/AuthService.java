package org.crochet.auth.service;

import jakarta.servlet.http.HttpServletRequest;
import org.crochet.auth.dto.AuthResponse;
import org.crochet.auth.dto.LoginRequest;
import org.crochet.auth.dto.SignUpRequest;
import org.crochet.auth.dto.TokenResponse;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.EmailVerificationException;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.TokenException;
import org.crochet.common.exception.UnauthorizedException;
import org.crochet.security.TokenUtils;
import org.crochet.user.entity.User;
import org.crochet.user.mapper.UserMapper;
import org.crochet.user.service.UserService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Core authentication, registration, token refresh, and session management service.
 */
@Service
public class AuthService {
    private final UserService userService;
    private final RefreshTokenService refreshTokenService;
    private final JwtTokenService jwtTokenService;
    private final TokenBlacklistService tokenBlacklistService;
    private final EmailVerificationService emailVerificationService;

    public AuthService(UserService userService,
                       RefreshTokenService refreshTokenService,
                       JwtTokenService jwtTokenService,
                       TokenBlacklistService tokenBlacklistService,
                       EmailVerificationService emailVerificationService) {
        this.userService = userService;
        this.refreshTokenService = refreshTokenService;
        this.jwtTokenService = jwtTokenService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.emailVerificationService = emailVerificationService;
    }

    /**
     * Authenticates a user based on the provided login credentials.
     *
     * @param loginRequest The login request containing the user's email and password.
     * @return An AuthResponse containing the authentication token.
     */
    public AuthResponse authenticateUser(LoginRequest loginRequest) {
        var user = userService.validateUserCredentials(loginRequest.getEmail(), loginRequest.getPassword());
        if (!user.isEmailVerified()) {
            throw new EmailVerificationException(
                    ResultCode.MSG_EMAIL_NOT_VERIFIED.message(),
                    ResultCode.MSG_EMAIL_NOT_VERIFIED.code()
            );
        }
        var refreshToken = refreshTokenService.createRefreshToken(user.getId(), loginRequest.isRememberMe());
        var accessToken = jwtTokenService.generateToken(user.getId());
        return UserMapper.INSTANCE.toAuthResponse(user, accessToken, refreshToken.getToken());
    }

    /**
     * Registers a new user based on the provided sign-up request.
     *
     * @param signUpRequest The sign-up request containing user information.
     */
    @Transactional
    public void registerUser(SignUpRequest signUpRequest) {
        User user = userService.createUser(signUpRequest);
        emailVerificationService.sendVerificationEmail(user, signUpRequest.getEmail());
    }

    /**
     * Refresh token.
     *
     * @param refreshToken Refresh token
     * @return TokenResponse
     * @throws ResourceNotFoundException Refresh token not in database
     */
    public TokenResponse refreshToken(String refreshToken) {
        var rotatedToken = refreshTokenService.rotateRefreshToken(refreshToken);
        var accessToken = jwtTokenService.generateToken(rotatedToken.getUser().getId());
        return TokenResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rotatedToken.getToken())
                .build();
    }

    public void logout(HttpServletRequest request, String refreshToken) {
        refreshTokenService.revokeRefreshToken(refreshToken);
        blacklistAccessToken(request);
        SecurityContextHolder.clearContext();
    }

    public void logoutAll(HttpServletRequest request) {
        var accessToken = TokenUtils.getJwtFromAuthorizationHeader(request);
        if (!StringUtils.hasText(accessToken)) {
            throw new UnauthorizedException("Missing Authorization bearer token");
        }
        var userId = jwtTokenService.extractUsername(accessToken);
        refreshTokenService.revokeAllRefreshTokens(userId);
        tokenBlacklistService.addTokenToBlacklist(accessToken);
        SecurityContextHolder.clearContext();
    }

    public AuthResponse getCurrentUser(HttpServletRequest request) {
        var accessToken = TokenUtils.getJwtFromAuthorizationHeader(request);

        if (!StringUtils.hasText(accessToken)) {
            throw new UnauthorizedException("Missing Authorization bearer token");
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            throw new UnauthorizedException("Invalid access token");
        }
        var username = jwtTokenService.extractUsername(accessToken);
        var user = userService.getDetail(username);
        var refreshToken = refreshTokenService.findActiveToken(user.getId())
                .orElseThrow(() -> new TokenException(
                        ResultCode.MSG_REFRESH_TOKEN_NOT_FOUND.message(),
                        ResultCode.MSG_REFRESH_TOKEN_NOT_FOUND.code()));
        return UserMapper.INSTANCE.toAuthResponse(user, accessToken, refreshToken.getToken());
    }

    private void blacklistAccessToken(HttpServletRequest request) {
        var accessToken = TokenUtils.getJwtFromAuthorizationHeader(request);
        if (StringUtils.hasText(accessToken) && jwtTokenService.isTokenUnexpired(accessToken)) {
            tokenBlacklistService.addTokenToBlacklist(accessToken);
        }
    }
}
