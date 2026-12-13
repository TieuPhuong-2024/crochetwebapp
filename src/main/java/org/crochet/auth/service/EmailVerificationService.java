package org.crochet.auth.service;

import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import org.crochet.auth.entity.ConfirmationToken;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.EmailVerificationException;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.TokenException;
import org.crochet.common.exception.TooManyRequestsException;
import org.crochet.infrastructure.email.EmailSender;
import org.crochet.user.entity.User;
import org.crochet.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDateTime;

/**
 * Handles email verification link dispatch and confirmation token verification.
 */
@Service
public class EmailVerificationService {
    private final ConfirmTokenService confirmTokenService;
    private final UserService userService;
    private final EmailSender emailSender;
    private final AuthEmailTemplateBuilder emailTemplateBuilder;

    public EmailVerificationService(ConfirmTokenService confirmTokenService,
                                    UserService userService,
                                    EmailSender emailSender,
                                    AuthEmailTemplateBuilder emailTemplateBuilder) {
        this.confirmTokenService = confirmTokenService;
        this.userService = userService;
        this.emailSender = emailSender;
        this.emailTemplateBuilder = emailTemplateBuilder;
    }

    /**
     * Creates or updates a confirmation token and sends the verification email.
     *
     * @param user           the user to verify
     * @param recipientEmail the recipient email address
     */
    public void sendVerificationEmail(User user, String recipientEmail) {
        ConfirmationToken confirmationToken = confirmTokenService.createOrUpdate(user);
        String baseUri = ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();
        String link = emailTemplateBuilder.buildVerificationLink(baseUri, confirmationToken.getToken());
        String emailBody = emailTemplateBuilder.buildVerificationEmail(recipientEmail, link);
        emailSender.send(recipientEmail, ResultCode.CONFIRM_YOUR_EMAIL.message(), emailBody);
    }

    /**
     * Resend link to activate account.
     *
     * @param email recipient email address
     * @throws ResourceNotFoundException User not found
     */
    @RateLimiter(name = "resendEmail", fallbackMethod = "resendVerificationEmailFallback")
    @Retry(name = "resendEmail")
    public void resendVerificationEmail(String email) {
        User user = userService.getByEmail(email);
        sendVerificationEmail(user, email);
    }

    /**
     * Confirms a verification token and marks the user's email as verified.
     *
     * @param token confirmation token
     * @throws EmailVerificationException Email already confirmed
     * @throws TokenException             Token expired
     */
    @Transactional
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

        confirmTokenService.updateConfirmedAt(token, LocalDateTime.now());
        userService.verifyEmail(confirmationToken.getUser().getEmail());
    }

    @SuppressWarnings("unused")
    private void resendVerificationEmailFallback(String email, Throwable t) {
        throw new TooManyRequestsException(ResultCode.RATE_LIMIT_MESSAGE.message(),
                ResultCode.RATE_LIMIT_MESSAGE.code());
    }
}
