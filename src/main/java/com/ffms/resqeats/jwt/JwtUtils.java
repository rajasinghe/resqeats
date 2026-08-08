package com.ffms.resqeats.jwt;

import com.ffms.resqeats.exception.security.TokenExpiredException;
import com.ffms.resqeats.security.CustomUserDetails;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;

/**
 * JWT generation and validation.
 *
 * <p>Claims:</p>
 * <ul>
 *   <li>{@code sub}   — userId</li>
 *   <li>{@code role}  — {@link com.ffms.resqeats.user.enums.UserRole} name</li>
 *   <li>{@code email} — for audit logging</li>
 *   <li>{@code jti}, {@code iat}, {@code exp}</li>
 * </ul>
 *
 * <p>The token identifies the caller; it is not the authorization record. The
 * filter reloads the user on each request, so role and account status always
 * reflect the database rather than whatever was true at login.</p>
 */
@Component
public class JwtUtils {
    private static final Logger logger = LoggerFactory.getLogger(JwtUtils.class);

    @Value("${resqeats.app.jwtSecret}")
    private String jwtSecret;

    @Value("${resqeats.app.jwtExpirationMs}")
    private int jwtExpirationMs;

    /**
     * Generate a signed access token for the given user.
     */
    public String generateToken(CustomUserDetails userDetails) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtExpirationMs);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userDetails.getId().toString())
                .claim("role", userDetails.getRole())
                .claim("email", userDetails.getEmail())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key(), Jwts.SIG.HS512)
                .compact();
    }

    private SecretKey key() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
    }

    /**
     * Get the user ID (the {@code sub} claim) from a token.
     */
    public String getUserIdFromJwtToken(String token) {
        return getClaims(token).getSubject();
    }

    /**
     * Validate a token's signature and expiry.
     *
     * @throws RuntimeException (various subtypes) when the token is unusable
     */
    public boolean validateJwtToken(String authToken) {
        try {
            Jwts.parser().verifyWith(key()).build().parseSignedClaims(authToken);
            return true;
        } catch (MalformedJwtException e) {
            logger.error("Invalid JWT token: {}", e.getMessage());
            throw new MalformedJwtException("Invalid JWT token!");
        } catch (ExpiredJwtException e) {
            logger.error("JWT token is expired: {}", e.getMessage());
            throw new TokenExpiredException("JWT token is expired!");
        } catch (UnsupportedJwtException e) {
            logger.error("JWT token is unsupported: {}", e.getMessage());
            throw new UnsupportedJwtException("JWT token is unsupported!");
        } catch (IllegalArgumentException e) {
            logger.error("JWT claims string is empty: {}", e.getMessage());
            throw new IllegalArgumentException("JWT claims string is empty!");
        } catch (SignatureException e) {
            logger.error("JWT signature does not match locally computed signature: {}", e.getMessage());
            throw new SignatureException("JWT signature does not match locally computed signature!");
        }
    }

    /**
     * Get claims from token (for inspection).
     */
    public Claims getClaims(String token) {
        return Jwts.parser()
                .verifyWith(key())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * Get expiration time in milliseconds.
     */
    public int getJwtExpirationMs() {
        return jwtExpirationMs;
    }
}
