package org.crochet.auth.dto;

public record AuthResponse(
        String userId,
        String email,
        String role,
        String accessToken,
        String refreshToken,
        String tokenType,
        String imageUrl) {

    public AuthResponse {
        if (tokenType == null) {
            tokenType = "Bearer";
        }
    }
}
