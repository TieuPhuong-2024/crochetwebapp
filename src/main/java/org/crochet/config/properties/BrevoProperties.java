package org.crochet.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Brevo (formerly Sendinblue) transaction email settings.
 * See <a href="https://developers.brevo.com/reference/sendtransacemail">POST /v3/smtp/email</a>.
 */
@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "brevo")
public class BrevoProperties {

    /**
     * Brevo API v3 key. Sent in the {@code api-key} header.
     */
    private String apiKey;

    /**
     * Brevo API base URL.
     */
    @NotBlank
    private String baseUrl = "https://api.brevo.com/v3";

    @Valid
    private final Sender sender = new Sender();

    @Getter
    @Setter
    public static final class Sender {
        @NotBlank
        @Email
        private String email;

        @NotBlank
        private String name;
    }
}
