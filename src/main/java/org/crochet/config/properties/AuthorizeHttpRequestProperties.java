package org.crochet.config.properties;

import lombok.Data;

@Data
public class AuthorizeHttpRequestProperties {
    private String[] allowedOrigins;
}
