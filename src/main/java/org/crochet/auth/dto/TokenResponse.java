package org.crochet.auth.dto;

public record TokenResponse(
        String accessToken,
        String refreshToken) {
}
