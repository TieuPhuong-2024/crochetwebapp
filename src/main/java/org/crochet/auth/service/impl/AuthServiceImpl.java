package org.crochet.auth.service.impl;

import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import jakarta.servlet.http.HttpServletRequest;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.EmailVerificationException;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.TokenException;
import org.crochet.common.exception.TooManyRequestsException;
import org.crochet.common.exception.UnauthorizedException;
import org.crochet.user.mapper.UserMapper;
import org.crochet.auth.entity.ConfirmationToken;
import org.crochet.auth.entity.PasswordResetToken;
import org.crochet.user.entity.User;
import org.crochet.auth.dto.LoginRequest;
import org.crochet.auth.dto.PasswordResetRequest;
import org.crochet.auth.dto.SignUpRequest;
import org.crochet.auth.dto.AuthResponse;
import org.crochet.auth.dto.TokenResponse;
import org.crochet.auth.service.AuthService;
import org.crochet.auth.service.ConfirmTokenService;
import org.crochet.infrastructure.email.EmailSender;
import org.crochet.auth.service.JwtTokenService;
import org.crochet.auth.service.PasswordResetTokenService;
import org.crochet.auth.service.RefreshTokenService;
import org.crochet.auth.service.TokenBlacklistService;
import org.crochet.user.service.UserService;
import org.crochet.common.util.ObjectUtils;
import org.crochet.security.TokenUtils;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDateTime;

/**
 * AuthServiceImpl class
 */
@Service
public class AuthServiceImpl implements AuthService {
    private final ConfirmTokenService confirmTokenService;
    private final PasswordResetTokenService passwordResetTokenService;
    private final UserService userService;
    private final EmailSender emailSender;
    private final RefreshTokenService refreshTokenService;
    private final JwtTokenService jwtTokenService;
    private final TokenBlacklistService tokenBlacklistService;

    @Value("${app.frontendUrl}")
    private String frontendUrl;

    /**
     * Constructor
     *
     * @param confirmTokenService       ConfirmTokenService
     * @param passwordResetTokenService PasswordResetTokenService
     * @param userService               UserService
     * @param emailSender               EmailSender
     * @param refreshTokenService       RefreshTokenService
     * @param jwtTokenService           JwtTokenService
     * @param tokenBlacklistService     TokenBlacklistService
     */
    public AuthServiceImpl(ConfirmTokenService confirmTokenService,
                           PasswordResetTokenService passwordResetTokenService,
                           UserService userService,
                           EmailSender emailSender,
                           RefreshTokenService refreshTokenService,
                           JwtTokenService jwtTokenService,
                           TokenBlacklistService tokenBlacklistService) {
        this.confirmTokenService = confirmTokenService;
        this.passwordResetTokenService = passwordResetTokenService;
        this.userService = userService;
        this.emailSender = emailSender;
        this.refreshTokenService = refreshTokenService;
        this.jwtTokenService = jwtTokenService;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    /**
     * Authenticates a user based on the provided login credentials.
     *
     * @param loginRequest The login request containing the user's email and password.
     * @return An AuthResponse containing the authentication token.
     */
    @Override
    public AuthResponse authenticateUser(LoginRequest loginRequest) {
        // Check email and password
        var user = userService.validateUserCredentials(loginRequest.getEmail(), loginRequest.getPassword());
        // Check email verified
        if (!user.isEmailVerified()) {
            throw new EmailVerificationException(
                    ResultCode.MSG_EMAIL_NOT_VERIFIED.message(),
                    ResultCode.MSG_EMAIL_NOT_VERIFIED.code()
            );
        }
        // Create refresh token
        var refreshToken = refreshTokenService.createRefreshToken(user.getId(), loginRequest.isRememberMe());
        // Get access token
        var accessToken = jwtTokenService.generateToken(user.getId());
        // Return the authentication token in an AuthResponse
        return UserMapper.INSTANCE.toAuthResponse(user, accessToken, refreshToken.getToken());
    }

    /**
     * Registers a new user based on the provided sign-up request.
     *
     * @param signUpRequest The sign-up request containing user information.
     */
    @Override
    @Transactional
    public void registerUser(SignUpRequest signUpRequest) {
        // Create or update user
        User user = userService.createUser(signUpRequest);

        // Create or update confirmation token
        ConfirmationToken confirmationToken = confirmTokenService.createOrUpdate(user);

        // Build the base URI
        String baseUri = ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();

        // Build the confirmation link
        String link = baseUri + "/api/v1/auth/confirm?token=" + confirmationToken.getToken();

        // Send confirmation email
        emailSender.send(signUpRequest.getEmail(),
                ResultCode.CONFIRM_YOUR_EMAIL.message(),
                buildEmailLink(signUpRequest.getEmail(),
                        link,
                        ResultCode.CONFIRM_YOUR_EMAIL.message(),
                        ResultCode.MSG_ACCOUNT_ACTIVATION_LINK.message(),
                        ResultCode.ACTIVE_NOW.message()));
    }

    /**
     * Resend link to active
     *
     * @throws ResourceNotFoundException User not found
     */
    @Override
    @RateLimiter(name = "resendEmail", fallbackMethod = "resendVerificationEmailFallback")
    @Retry(name = "resendEmail")
    public void resendVerificationEmail(String email) {
        // If user don't exist, ResourceNotFoundException will be thrown
        User user = userService.getByEmail(email);

        // Create or update confirmation token
        ConfirmationToken confirmationToken = confirmTokenService.createOrUpdate(user);

        // Build the base URI
        String baseUri = ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();

        // Build the confirmation link
        String link = baseUri + "/api/v1/auth/confirm?token=" + confirmationToken.getToken();

        // Send confirmation email
        emailSender.send(email, ResultCode.CONFIRM_YOUR_EMAIL.message(),
                buildEmailLink(email,
                        link,
                        ResultCode.CONFIRM_YOUR_EMAIL.message(),
                        ResultCode.MSG_ACCOUNT_ACTIVATION_LINK.message(),
                        ResultCode.ACTIVE_NOW.message()));
    }

    /**
     * Confirmation token
     *
     * @param token Token
     * @throws EmailVerificationException Email already confirmed
     * @throws TokenException             Token expired
     */
    @Transactional
    @Override
    public void confirmToken(String token) {
        var confirmationToken = confirmTokenService.getToken(token);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiredAt = confirmationToken.getExpiresAt();
        LocalDateTime confirmedAt = confirmationToken.getConfirmedAt();

        if (confirmedAt != null) {
            throw new EmailVerificationException(
                    ResultCode.MSG_EMAIL_ALREADY_CONFIRMED.message(),
                    ResultCode.MSG_EMAIL_ALREADY_CONFIRMED.code()
            );
        }

        if (expiredAt.isBefore(now)) {
            throw new TokenException(
                    ResultCode.MSG_TOKEN_EXPIRED.message(),
                    ResultCode.MSG_TOKEN_EXPIRED.code()
            );
        }

        // Update confirmedAt
        confirmTokenService.updateConfirmedAt(token, LocalDateTime.now());

        // Update emailVerified to true
        userService.verifyEmail(confirmationToken.getUser().getEmail());
    }

    /**
     * Build email link
     *
     * @param name         Name of user or email
     * @param link         Link
     * @param subjectEmail Subject email
     * @param contentEmail Content email
     * @param contentLink  Content link
     * @return Email link
     */
    private String buildEmailLink(String name, String link, String subjectEmail, String contentEmail,
                                  String contentLink) {
        return "<div style=\"font-family:Helvetica,Arial,sans-serif;font-size:16px;margin:0;color:#0b0c0c\">\n" +
                "\n" +
                "<span style=\"display:none;font-size:1px;color:#fff;max-height:0\"></span>\n" +
                "\n" +
                "  <table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse;min-width:100%;width:100%!important\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n" +
                "    <tbody><tr>\n" +
                "      <td width=\"100%\" height=\"53\" bgcolor=\"#0b0c0c\">\n" +
                "        \n" +
                "        <table role=\"presentation\" width=\"100%\" style=\"border-collapse:collapse;max-width:580px\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" align=\"center\">\n" +
                "          <tbody><tr>\n" +
                "            <td width=\"70\" bgcolor=\"#0b0c0c\" valign=\"middle\">\n" +
                "                <table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse\">\n" +
                "                  <tbody><tr>\n" +
                "                    <td style=\"padding-left:10px\">\n" +
                "                  \n" +
                "                    </td>\n" +
                "                    <td style=\"font-size:28px;line-height:1.315789474;Margin-top:4px;padding-left:10px\">\n" +
                "                      <span style=\"font-family:Helvetica,Arial,sans-serif;font-weight:700;color:#ffffff;text-decoration:none;vertical-align:top;display:inline-block\">" +
                subjectEmail + "</span>\n" +
                "                    </td>\n" +
                "                  </tr>\n" +
                "                </tbody></table>\n" +
                "              </a>\n" +
                "            </td>\n" +
                "          </tr>\n" +
                "        </tbody></table>\n" +
                "        \n" +
                "      </td>\n" +
                "    </tr>\n" +
                "  </tbody></table>\n" +
                "  <table role=\"presentation\" class=\"m_-6186904992287805515content\" align=\"center\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;max-width:580px;width:100%!important\" width=\"100%\">\n" +
                "    <tbody><tr>\n" +
                "      <td width=\"10\" height=\"10\" valign=\"middle\"></td>\n" +
                "      <td>\n" +
                "        \n" +
                "                <table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse\">\n" +
                "                  <tbody><tr>\n" +
                "                    <td bgcolor=\"#1D70B8\" width=\"100%\" height=\"10\"></td>\n" +
                "                  </tr>\n" +
                "                </tbody></table>\n" +
                "        \n" +
                "      </td>\n" +
                "      <td width=\"10\" valign=\"middle\" height=\"10\"></td>\n" +
                "    </tr>\n" +
                "  </tbody></table>\n" +
                "\n" +
                "\n" +
                "\n" +
                "  <table role=\"presentation\" class=\"m_-6186904992287805515content\" align=\"center\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;max-width:580px;width:100%!important\" width=\"100%\">\n" +
                "    <tbody><tr>\n" +
                "      <td height=\"30\"><br></td>\n" +
                "    </tr>\n" +
                "    <tr>\n" +
                "      <td width=\"10\" valign=\"middle\"><br></td>\n" +
                "      <td style=\"font-family:Helvetica,Arial,sans-serif;font-size:19px;line-height:1.315789474;max-width:560px\">\n" +
                "        \n" +
                "            <p style=\"Margin:0 0 20px 0;font-size:19px;line-height:25px;color:#0b0c0c\">Hi " + name +
                ",</p><p style=\"Margin:0 0 20px 0;font-size:19px;line-height:25px;color:#0b0c0c\"> " + contentEmail +
                " </p><blockquote style=\"Margin:0 0 20px 0;border-left:10px solid #b1b4b6;padding:15px 0 0.1px 15px;font-size:19px;line-height:25px\"><p style=\"Margin:0 0 20px 0;font-size:19px;line-height:25px;color:#0b0c0c\"> <a href=\"" +
                link + "\">" + contentLink +
                "</a> </p></blockquote>\n Link will expire in 15 minutes. <p>See you soon</p>" +
                "        \n" +
                "      </td>\n" +
                "      <td width=\"10\" valign=\"middle\"><br></td>\n" +
                "    </tr>\n" +
                "    <tr>\n" +
                "      <td height=\"30\"><br></td>\n" +
                "    </tr>\n" +
                "  </tbody></table><div class=\"yj6qo\"></div><div class=\"adL\">\n" +
                "\n" +
                "</div></div>";
    }

    /**
     * Reset password link
     *
     * @param email Email
     * @throws ResourceNotFoundException User not found
     */
    @Transactional
    @Override
    @RateLimiter(name = "passwordResetRateLimiter", fallbackMethod = "resetPasswordLinkFallback")
    public void resetPasswordLink(String email) {
        // Check user
        User user = userService.getByEmail(email);

        // Build password reset token
        var passwordResetToken = passwordResetTokenService.createOrUpdatePasswordResetToken(user);

        String link = frontendUrl + "/reset-password?token=" + passwordResetToken.getToken();

        // Send password reset link to email
        var passwordResetLink =
                buildEmailLink(email,
                        link,
                        ResultCode.RESET_NOTIFICATION.message(),
                        ResultCode.MSG_RESET_PASSWORD_LINK.message(),
                        ResultCode.RESET_PASSWORD.message());
        emailSender.send(email, ResultCode.RESET_NOTIFICATION.message(), passwordResetLink);
    }

    /**
     * Reset password
     *
     * @param token                Token
     * @param passwordResetRequest PasswordResetRequest
     * @throws TokenException            Password reset token is expired
     * @throws ResourceNotFoundException User not found with current token
     */
    @Transactional
    @Override
    public void resetPassword(String token, PasswordResetRequest passwordResetRequest) {
        // Get PasswordResetToken
        PasswordResetToken passwordResetToken = passwordResetTokenService.getPasswordResetToken(token);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiredAt = passwordResetToken.getExpiresAt();

        if (expiredAt.isBefore(now)) {
            throw new TokenException(
                    ResultCode.MSG_PASSWORD_RESET_TOKEN_EXPIRED.message(),
                    ResultCode.MSG_PASSWORD_RESET_TOKEN_EXPIRED.code()
            );
        }

        // Get email by token
        String email = passwordResetTokenService.getEmailByToken(token);

        // Update user
        userService.updatePassword(passwordResetRequest.getNewPassword(), email);

        // Delete password reset token
        passwordResetTokenService.deletePasswordToken(passwordResetToken);
    }

    /**
     * Refresh token
     *
     * @param refreshToken Refresh token
     * @return TokenResponse
     * @throws ResourceNotFoundException Refresh token not in database
     */
    @Override
    public TokenResponse refreshToken(String refreshToken) {
        var rotatedToken = refreshTokenService.rotateRefreshToken(refreshToken);
        var accessToken = jwtTokenService.generateToken(rotatedToken.getUser().getId());
        return TokenResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rotatedToken.getToken())
                .build();
    }

    @Override
    public void logout(HttpServletRequest request, String refreshToken) {
        refreshTokenService.revokeRefreshToken(refreshToken);
        blacklistAccessToken(request);
        SecurityContextHolder.clearContext();
    }

    @Override
    public void logoutAll(HttpServletRequest request) {
        var accessToken = TokenUtils.getJwtFromAuthorizationHeader(request);
        if (!ObjectUtils.hasText(accessToken)) {
            throw new UnauthorizedException("Missing Authorization bearer token");
        }
        var userId = jwtTokenService.extractUsername(accessToken);
        refreshTokenService.revokeAllRefreshTokens(userId);
        tokenBlacklistService.addTokenToBlacklist(accessToken);
        SecurityContextHolder.clearContext();
    }

    private void blacklistAccessToken(HttpServletRequest request) {
        var accessToken = TokenUtils.getJwtFromAuthorizationHeader(request);
        if (ObjectUtils.hasText(accessToken) && jwtTokenService.isTokenUnexpired(accessToken)) {
            tokenBlacklistService.addTokenToBlacklist(accessToken);
        }
    }

    /**
     * Fallback method for resetPasswordLinkFallback
     * @param email Email
     * @param t Throwable
     */
    @SuppressWarnings("unused")
    private void resetPasswordLinkFallback(String email, Throwable t) {
        throw new TooManyRequestsException(ResultCode.RATE_LIMIT_MESSAGE.message(),
                ResultCode.RATE_LIMIT_MESSAGE.code());
    }

    /**
     * Fallback method for resendVerificationEmail
     *
     * @param email Email
     * @param t     Throwable
     */
    @SuppressWarnings("unused")
    private void resendVerificationEmailFallback(String email, Throwable t) {
        throw new TooManyRequestsException(ResultCode.RATE_LIMIT_MESSAGE.message(),
                ResultCode.RATE_LIMIT_MESSAGE.code());
    }

    @Override
    public AuthResponse getCurrentUser(HttpServletRequest request) {
        var accessToken = TokenUtils.getJwtFromAuthorizationHeader(request);

        if (!ObjectUtils.hasText(accessToken)) {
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
}
