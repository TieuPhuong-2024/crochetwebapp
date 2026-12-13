package org.crochet.auth.service;

import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import org.crochet.auth.entity.ConfirmationToken;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.EmailVerificationException;
import org.crochet.common.exception.TokenException;
import org.crochet.infrastructure.email.EmailSender;
import org.crochet.user.entity.User;
import org.crochet.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    @Mock
    private ConfirmTokenService confirmTokenService;
    @Mock
    private UserService userService;
    @Mock
    private EmailSender emailSender;
    @Mock
    private AuthEmailTemplateBuilder emailTemplateBuilder;

    @InjectMocks
    private EmailVerificationService emailVerificationService;

    @AfterEach
    void resetRequestAttributes() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void sendVerificationEmail_createsTokenAndSendsRenderedEmail() {
        bindCurrentRequest("https", "api.littlecrochet.vn", 443);
        var user = User.builder().id("user-1").email("alice@example.com").build();
        var token = ConfirmationToken.builder().token("confirm-tok").user(user).build();
        when(confirmTokenService.createOrUpdate(user)).thenReturn(token);
        when(emailTemplateBuilder.buildVerificationLink("https://api.littlecrochet.vn", "confirm-tok"))
                .thenReturn("https://api.littlecrochet.vn/api/v1/auth/confirm?token=confirm-tok");
        when(emailTemplateBuilder.buildVerificationEmail("alice@example.com",
                "https://api.littlecrochet.vn/api/v1/auth/confirm?token=confirm-tok"))
                .thenReturn("<html>verify</html>");

        emailVerificationService.sendVerificationEmail(user, "alice@example.com");

        verify(emailSender).send("alice@example.com", ResultCode.CONFIRM_YOUR_EMAIL.message(), "<html>verify</html>");
    }

    @Test
    void resendVerificationEmail_looksUpUserAndDispatchesVerificationEmail() {
        bindCurrentRequest("http", "localhost", 8080);
        var user = User.builder().id("user-1").email("alice@example.com").build();
        var token = ConfirmationToken.builder().token("confirm-tok").user(user).build();
        when(userService.getByEmail("alice@example.com")).thenReturn(user);
        when(confirmTokenService.createOrUpdate(user)).thenReturn(token);
        when(emailTemplateBuilder.buildVerificationLink("http://localhost:8080", "confirm-tok"))
                .thenReturn("http://localhost:8080/api/v1/auth/confirm?token=confirm-tok");
        when(emailTemplateBuilder.buildVerificationEmail("alice@example.com",
                "http://localhost:8080/api/v1/auth/confirm?token=confirm-tok"))
                .thenReturn("<html>resend</html>");

        emailVerificationService.resendVerificationEmail("alice@example.com");

        verify(userService).getByEmail("alice@example.com");
        verify(emailSender).send("alice@example.com", ResultCode.CONFIRM_YOUR_EMAIL.message(), "<html>resend</html>");
    }

    @Test
    void resendVerificationEmail_preservesRateLimiterAndRetryAnnotations() throws NoSuchMethodException {
        var method = EmailVerificationService.class.getMethod("resendVerificationEmail", String.class);
        var rateLimiter = method.getAnnotation(RateLimiter.class);
        var retry = method.getAnnotation(Retry.class);

        assertThat(rateLimiter).isNotNull();
        assertThat(rateLimiter.name()).isEqualTo("resendEmail");
        assertThat(rateLimiter.fallbackMethod()).isEqualTo("resendVerificationEmailFallback");
        assertThat(retry).isNotNull();
        assertThat(retry.name()).isEqualTo("resendEmail");
    }

    @Test
    void confirmToken_validToken_marksConfirmedAndVerifiesEmail() {
        var user = User.builder().id("user-1").email("alice@example.com").build();
        var token = ConfirmationToken.builder()
                .token("confirm-tok")
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .user(user)
                .build();
        when(confirmTokenService.getToken("confirm-tok")).thenReturn(token);

        emailVerificationService.confirmToken("confirm-tok");

        verify(confirmTokenService).updateConfirmedAt(eq("confirm-tok"), any(LocalDateTime.class));
        verify(userService).verifyEmail("alice@example.com");
    }

    @Test
    void confirmToken_alreadyConfirmed_throwsEmailVerificationException() {
        var token = ConfirmationToken.builder()
                .token("confirm-tok")
                .confirmedAt(LocalDateTime.now().minusMinutes(1))
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .build();
        when(confirmTokenService.getToken("confirm-tok")).thenReturn(token);

        assertThatThrownBy(() -> emailVerificationService.confirmToken("confirm-tok"))
                .isInstanceOfSatisfying(EmailVerificationException.class, error ->
                        assertThat(error.getMessageCode()).isEqualTo(ResultCode.MSG_EMAIL_ALREADY_CONFIRMED.code()));

        verify(userService, never()).verifyEmail(any());
    }

    @Test
    void confirmToken_expiredToken_throwsTokenException() {
        var token = ConfirmationToken.builder()
                .token("confirm-tok")
                .expiresAt(LocalDateTime.now().minusMinutes(1))
                .build();
        when(confirmTokenService.getToken("confirm-tok")).thenReturn(token);

        assertThatThrownBy(() -> emailVerificationService.confirmToken("confirm-tok"))
                .isInstanceOfSatisfying(TokenException.class, error ->
                        assertThat(error.getMessageCode()).isEqualTo(ResultCode.MSG_TOKEN_EXPIRED.code()));

        verify(confirmTokenService, never()).updateConfirmedAt(any(), any());
        verify(userService, never()).verifyEmail(any());
    }

    private void bindCurrentRequest(String scheme, String host, int port) {
        var request = new MockHttpServletRequest();
        request.setScheme(scheme);
        request.setServerName(host);
        request.setServerPort(port);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
