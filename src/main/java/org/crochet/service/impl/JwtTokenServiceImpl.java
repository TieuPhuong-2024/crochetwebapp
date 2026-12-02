package org.crochet.service.impl;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SecurityException;
import lombok.extern.slf4j.Slf4j;
import org.crochet.model.User;
import org.crochet.properties.AppProperties;
import org.crochet.service.JwtTokenService;
import org.crochet.service.TokenBlacklistService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * TokenProvider class
 */
@Slf4j
@Service
public class JwtTokenServiceImpl implements JwtTokenService {

    private final AppProperties appProperties;
    private final TokenBlacklistService tokenBlacklistService;

    /**
     * Constructor
     *
     * @param appProperties         AppProperties
     * @param tokenBlacklistService TokenBlacklistService
     */
    public JwtTokenServiceImpl(AppProperties appProperties,
            TokenBlacklistService tokenBlacklistService) {
        this.appProperties = appProperties;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    /**
     * Creates a JWT token for the provided Authentication object.
     *
     * @param auth The Authentication object representing the authenticated user.
     * @return The created JWT token.
     */
    @Override
    public String createToken(Authentication auth) {
        // Get the UserPrincipal from the Authentication object
        User userPrincipal = (User) auth.getPrincipal();

        // Get the current date and time
        Date now = new Date();

        // Expire date
        Date expiryDate = new Date(now.getTime() + appProperties.getAuth().getTokenExpirationMs());

        // Build and sign the JWT token
        return Jwts.builder()
                .subject(userPrincipal.getId()) // Set the subject of the token as the user ID
                .issuedAt(new Date()) // Set the issued date as the current date
                .expiration(expiryDate) // Set the token expiration date
                .signWith(getKey()) // Sign the token using the key and algorithm
                .compact(); // Compact the token into its final string representation
    }

    /**
     * Extracts the username from the provided token.
     *
     * @param token The token from which to extract the username.
     * @return The username extracted from the token.
     */
    @Override
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    /**
     * Extracts a claim from the provided token using the specified claims resolver
     * function.
     *
     * @param token          The token from which to extract the claim.
     * @param claimsResolver The claims resolver function to use.
     * @param <T>            The type of the claim to extract.
     * @return The extracted claim.
     */
    @Override
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    /**
     * Validates the provided token against the specified UserDetails object.
     *
     * @param token       The token to validate.
     * @param userDetails The UserDetails object to validate against.
     * @return true if the token is valid for the user, false otherwise.
     */
    @Override
    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername())) && !isTokenExpired(token);
    }

    /**
     * Generates a JWT token for the specified username.
     *
     * @param username The username for which to generate the token.
     * @return The generated JWT token.
     */
    @Override
    public String generateToken(String username) {
        return generateToken(new HashMap<>(), username);
    }

    /**
     * Generates a JWT token for the specified username with the specified extra
     * claims.
     *
     * @param extraClaims The extra claims to include in the token.
     * @param username    The username for which to generate the token.
     * @return The generated JWT token.
     */
    @Override
    public String generateToken(
            Map<String, Object> extraClaims,
            String username) {
        return buildToken(extraClaims, username, appProperties.getAuth().getTokenExpirationMs());
    }

    /**
     * Builds a JWT token with the specified extra claims, username, and expiration
     * time.
     *
     * @param extraClaims The extra claims to include in the token.
     * @param username    The username for which to generate the token.
     * @param expiration  The expiration time for the token.
     * @return The generated JWT token.
     */
    private String buildToken(
            Map<String, Object> extraClaims,
            String username,
            long expiration) {
        return Jwts
                .builder()
                .claims(extraClaims)
                .subject(username)
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getKey())
                .compact();
    }

    /**
     * Checks if the provided token is expired.
     *
     * @param token The token to check.
     * @return true if the token is expired, false otherwise.
     */
    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    /**
     * Extracts the expiration date from the provided token.
     *
     * @param token The token from which to extract the expiration date.
     * @return The expiration date extracted from the token.
     */
    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    /**
     * Extracts all claims from the provided token.
     *
     * @param token The token from which to extract the claims.
     * @return The claims extracted from the token.
     */
    private Claims extractAllClaims(String token) {
        return Jwts
                .parser()
                .verifyWith((SecretKey) getKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Retrieves the cryptographic key used for token generation and validation.
     *
     * @return The cryptographic key.
     */
    private Key getKey() {
        String tokenSecret = appProperties.getAuth().getTokenSecret();
        
        byte[] keyBytes = Decoders.BASE64.decode(tokenSecret);

        // Create and return an HMAC-based cryptographic key using the decoded key bytes
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Extracts the user ID from the provided token.
     *
     * @param token The token from which to extract the user ID.
     * @return The user ID extracted from the token.
     */
    @Deprecated
    @Override
    public String getUserIdFromToken(String token) {
        // Parse the token, validate its signature, and retrieve the claims
        Claims claims = Jwts.parser()
                .verifyWith((SecretKey) getKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        // Extract and return the user ID from the claims
        return claims.getSubject();
    }

    /**
     * Validates the authenticity and integrity of the provided JWT token.
     *
     * @param authToken The JWT token to validate.
     * @return true if the token is valid, false otherwise.
     */
    @Override
    public boolean validateToken(String authToken) {
        
        try {
            // Parse the token and validate it using the configured signing key
            Jwts.parser()
                    .verifyWith((SecretKey) getKey())
                    .build()
                    .parseSignedClaims(authToken);

            // Check if the token is blacklisted
            if (tokenBlacklistService.isTokenBlacklisted(authToken)) {
                log.warn("Token is blacklisted");
                return false;
            }

            // If no exception is thrown during parsing and validation, the token is
            // considered valid
            return true;
        } catch (SecurityException ex) {
            log.error("Invalid JWT signature: {}", ex.getMessage());
        } catch (MalformedJwtException ex) {
            log.error("Invalid JWT token format: {}", ex.getMessage());
        } catch (ExpiredJwtException ex) {
            log.debug("Expired JWT token: {}", ex.getMessage());
        } catch (UnsupportedJwtException ex) {
            log.error("Unsupported JWT token: {}", ex.getMessage());
        } catch (IllegalArgumentException ex) {
            log.error("JWT claims string is empty: {}", ex.getMessage());
        } catch (Exception ex) {
            log.error("Unexpected error during JWT validation: {} - {}", ex.getClass().getSimpleName(), ex.getMessage());
        }
        // If an exception is caught during parsing or validation, the token is
        // considered invalid
        return false;
    }

    @Override
    public boolean isTokenUnexpired(String token) {
        if (!StringUtils.hasText(token)) {
            return false;
        }
        try {
            Jwts.parser()
                    .verifyWith((SecretKey) getKey())
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }
}
