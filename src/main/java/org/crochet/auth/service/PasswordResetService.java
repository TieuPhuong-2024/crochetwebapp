package org.crochet.auth.service;

import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import org.crochet.auth.dto.PasswordResetRequest;
import org.crochet.auth.entity.PasswordResetToken;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.TokenException;
import org.crochet.common.exception.TooManyRequestsException;
import org.crochet.infrastructure.email.EmailSender;
import org.crochet.user.entity.User;
import org.crochet.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Handles password reset link requests and password resets.
 */
@Service
public class PasswordResetService {
    private final PasswordResetTokenService passwordResetTokenService;
    private final UserService userService;
    private final EmailSender emailSender;
    private final AuthEmailTemplateBuilder emailTemplateBuilder;

    public PasswordResetService(PasswordResetTokenService passwordResetTokenService,
                                UserService userService,
                                EmailSender emailSender,
                                AuthEmailTemplateBuilder emailTemplateBuilder) {
        this.passwordResetTokenService = passwordResetTokenService;
        this.userService = userService;
        this.emailSender = emailSender;
        this.emailTemplateBuilder = emailTemplateBuilder;
    }

    /**
     * Generates a password reset token and sends a reset link email.
     *
     * @param email Email
     * @throws ResourceNotFoundException User not found
     */
    @Transactional
    @RateLimiter(name = "passwordResetRateLimiter", fallbackMethod = "resetPasswordLinkFallback")
    public void resetPasswordLink(String email) {
        User user = userService.getByEmail(email);
        var passwordResetToken = passwordResetTokenService.createOrUpdatePasswordResetToken(user);
        String link = emailTemplateBuilder.buildPasswordResetLink(passwordResetToken.getToken());
        String emailBody = emailTemplateBuilder.buildPasswordResetEmail(email, link);
        emailSender.send(email, ResultCode.RESET_NOTIFICATION.message(), emailBody);
    }

    /**
     * Resets a user's password using a valid password reset token.
     *
     * @param token                Token
     * @param passwordResetRequest PasswordResetRequest
     * @throws TokenException            Password reset token is expired
     * @throws ResourceNotFoundException User not found with current token
     */
    @Transactional
    public void resetPassword(String token, PasswordResetRequest passwordResetRequest) {
        PasswordResetToken passwordResetToken = passwordResetTokenService.getPasswordResetToken(token);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiredAt = passwordResetToken.getExpiresAt();

        if (expiredAt.isBefore(now)) {
            throw new TokenException(
                    ResultCode.MSG_PASSWORD_RESET_TOKEN_EXPIRED.message(),
                    ResultCode.MSG_PASSWORD_RESET_TOKEN_EXPIRED.code()
            );
        }

        String email = passwordResetTokenService.getEmailByToken(token);
        userService.updatePassword(passwordResetRequest.getNewPassword(), email);
        passwordResetTokenService.deletePasswordToken(passwordResetToken);
    }

    @SuppressWarnings("unused")
    private void resetPasswordLinkFallback(String email, Throwable t) {
        throw new TooManyRequestsException(ResultCode.RATE_LIMIT_MESSAGE.message(),
                ResultCode.RATE_LIMIT_MESSAGE.code());
    }
}
