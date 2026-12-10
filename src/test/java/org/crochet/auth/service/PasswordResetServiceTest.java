package org.crochet.auth.service;

import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import org.crochet.auth.dto.PasswordResetRequest;
import org.crochet.auth.entity.PasswordResetToken;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.TokenException;
import org.crochet.infrastructure.email.EmailSender;
import org.crochet.user.entity.User;
import org.crochet.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock
    private PasswordResetTokenService passwordResetTokenService;
    @Mock
    private UserService userService;
    @Mock
    private EmailSender emailSender;
    @Mock
    private AuthEmailTemplateBuilder emailTemplateBuilder;

    @InjectMocks
    private PasswordResetService passwordResetService;

    @Test
    void resetPasswordLink_createsTokenAndSendsResetEmail() {
        var user = User.builder().id("user-1").email("alice@example.com").build();
        var resetToken = PasswordResetToken.builder().token("reset-tok").user(user).build();
        when(userService.getByEmail("alice@example.com")).thenReturn(user);
        when(passwordResetTokenService.createOrUpdatePasswordResetToken(user)).thenReturn(resetToken);
        when(emailTemplateBuilder.buildPasswordResetLink("reset-tok"))
                .thenReturn("https://app.littlecrochet.vn/reset-password?token=reset-tok");
        when(emailTemplateBuilder.buildPasswordResetEmail("alice@example.com",
                "https://app.littlecrochet.vn/reset-password?token=reset-tok"))
                .thenReturn("<html>reset</html>");

        passwordResetService.resetPasswordLink("alice@example.com");

        verify(emailSender).send("alice@example.com", ResultCode.RESET_NOTIFICATION.message(), "<html>reset</html>");
    }

    @Test
    void resetPasswordLink_preservesRateLimiterAnnotation() throws NoSuchMethodException {
        var method = PasswordResetService.class.getMethod("resetPasswordLink", String.class);
        var rateLimiter = method.getAnnotation(RateLimiter.class);

        assertThat(rateLimiter).isNotNull();
        assertThat(rateLimiter.name()).isEqualTo("passwordResetRateLimiter");
        assertThat(rateLimiter.fallbackMethod()).isEqualTo("resetPasswordLinkFallback");
    }

    @Test
    void resetPassword_validToken_updatesPasswordAndDeletesToken() {
        var resetToken = PasswordResetToken.builder()
                .token("reset-tok")
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .build();
        var request = new PasswordResetRequest();
        request.setNewPassword("NewSecret123!");
        when(passwordResetTokenService.getPasswordResetToken("reset-tok")).thenReturn(resetToken);
        when(passwordResetTokenService.getEmailByToken("reset-tok")).thenReturn("alice@example.com");

        passwordResetService.resetPassword("reset-tok", request);

        verify(userService).updatePassword("NewSecret123!", "alice@example.com");
        verify(passwordResetTokenService).deletePasswordToken(resetToken);
    }

    @Test
    void resetPassword_expiredToken_throwsTokenExceptionWithoutUpdatingPassword() {
        var resetToken = PasswordResetToken.builder()
                .token("reset-tok")
                .expiresAt(LocalDateTime.now().minusMinutes(1))
                .build();
        var request = new PasswordResetRequest();
        request.setNewPassword("NewSecret123!");
        when(passwordResetTokenService.getPasswordResetToken("reset-tok")).thenReturn(resetToken);

        assertThatThrownBy(() -> passwordResetService.resetPassword("reset-tok", request))
                .isInstanceOfSatisfying(TokenException.class, error ->
                        assertThat(error.getMessageCode()).isEqualTo(ResultCode.MSG_PASSWORD_RESET_TOKEN_EXPIRED.code()));

        verify(userService, never()).updatePassword(any(), any());
        verify(passwordResetTokenService, never()).deletePasswordToken(any());
    }
}
