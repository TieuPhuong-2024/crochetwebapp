package org.crochet.auth.service.impl;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.crochet.config.properties.AppProperties;
import org.crochet.auth.service.TokenBlacklistService;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class JwtTokenServiceImplTest {

    private static final String SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String OTHER_SECRET = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";

    private JwtTokenServiceImpl createService() {
        var appProperties = new AppProperties();
        appProperties.getAuth().setTokenSecret(SECRET);
        appProperties.getAuth().setTokenExpirationMs(900_000L);
        return new JwtTokenServiceImpl(appProperties, mock(TokenBlacklistService.class));
    }

    @Test
    void generateToken_usesConfiguredFifteenMinuteExpiration() {
        var appProperties = new AppProperties();
        appProperties.getAuth().setTokenSecret(SECRET);
        appProperties.getAuth().setTokenExpirationMs(900_000L);
        var jwtTokenService = new JwtTokenServiceImpl(appProperties, mock(TokenBlacklistService.class));

        var token = jwtTokenService.generateToken("user-1");

        var key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(appProperties.getAuth().getTokenSecret()));
        var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        var expirationMs = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertThat(expirationMs).isBetween(899_000L, 901_000L);
    }

    @Test
    void isTokenUnexpired_returnsTrueForFreshToken() {
        var jwtTokenService = createService();
        var token = jwtTokenService.generateToken("user-1");

        assertThat(jwtTokenService.isTokenUnexpired(token)).isTrue();
    }

    @Test
    void isTokenUnexpired_returnsFalseForExpiredToken() {
        var jwtTokenService = createService();
        var key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));
        var expiredToken = Jwts.builder()
                .subject("user-1")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(new Date(System.currentTimeMillis() - 60_000L))
                .signWith(key)
                .compact();

        assertThat(jwtTokenService.isTokenUnexpired(expiredToken)).isFalse();
    }

    @Test
    void isTokenUnexpired_returnsFalseForMalformedWrongSecretNullOrBlankToken() {
        var jwtTokenService = createService();
        var otherKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(OTHER_SECRET));
        var wrongSecretToken = Jwts.builder()
                .subject("user-1")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(otherKey)
                .compact();

        assertThat(jwtTokenService.isTokenUnexpired(wrongSecretToken)).isFalse();
        assertThat(jwtTokenService.isTokenUnexpired("not-a-jwt")).isFalse();
        assertThat(jwtTokenService.isTokenUnexpired(null)).isFalse();
        assertThat(jwtTokenService.isTokenUnexpired("   ")).isFalse();
    }
}
