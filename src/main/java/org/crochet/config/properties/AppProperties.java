package org.crochet.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Getter
@Component
@Validated
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    @Valid
    private final Auth auth = new Auth();

    @Valid
    private final OAuth2 oauth2 = new OAuth2();

    @Setter
    @Getter
    public static class Auth {
        @NotBlank
        private String tokenSecret;

        @Positive
        private long tokenExpirationMs;

        @Positive
        private long refreshTokenExpirationMs;

        @Positive
        private long refreshTokenRememberMeExpirationMs;
    }

    @Getter
    @Setter
    public static final class OAuth2 {
        @NotEmpty
        private List<String> authorizedRedirectUris;
    }
}
