package org.crochet.config.properties;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
public class AuthorizeHttpRequestProperties {
    @NotEmpty
    private String[] allowedOrigins;
}
