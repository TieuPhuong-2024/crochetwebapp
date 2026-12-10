package org.crochet.auth.service;

import org.crochet.common.enums.ResultCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthEmailTemplateBuilderTest {

    private final AuthEmailTemplateBuilder builder = new AuthEmailTemplateBuilder("https://app.littlecrochet.vn");

    @Test
    void buildVerificationLink_appendsConfirmEndpointAndToken() {
        var link = builder.buildVerificationLink("https://api.littlecrochet.vn", "tok-123");

        assertThat(link).isEqualTo("https://api.littlecrochet.vn/api/v1/auth/confirm?token=tok-123");
    }

    @Test
    void buildPasswordResetLink_appendsFrontendResetPathAndToken() {
        var link = builder.buildPasswordResetLink("reset-456");

        assertThat(link).isEqualTo("https://app.littlecrochet.vn/reset-password?token=reset-456");
    }

    @Test
    void buildVerificationEmail_rendersRecipientLinkAndActivationCopy() {
        var html = builder.buildVerificationEmail("alice@example.com", "https://api.littlecrochet.vn/api/v1/auth/confirm?token=tok-123");

        assertThat(html)
                .contains("Hi alice@example.com,")
                .contains("href=\"https://api.littlecrochet.vn/api/v1/auth/confirm?token=tok-123\"")
                .contains(ResultCode.CONFIRM_YOUR_EMAIL.message())
                .contains(ResultCode.MSG_ACCOUNT_ACTIVATION_LINK.message())
                .contains(ResultCode.ACTIVE_NOW.message())
                .contains("Link will expire in 15 minutes.");
    }

    @Test
    void buildPasswordResetEmail_rendersRecipientLinkAndResetCopy() {
        var html = builder.buildPasswordResetEmail("bob@example.com", "https://app.littlecrochet.vn/reset-password?token=reset-456");

        assertThat(html)
                .contains("Hi bob@example.com,")
                .contains("href=\"https://app.littlecrochet.vn/reset-password?token=reset-456\"")
                .contains(ResultCode.RESET_NOTIFICATION.message())
                .contains(ResultCode.MSG_RESET_PASSWORD_LINK.message())
                .contains(ResultCode.RESET_PASSWORD.message())
                .contains("Link will expire in 15 minutes.");
    }
}
