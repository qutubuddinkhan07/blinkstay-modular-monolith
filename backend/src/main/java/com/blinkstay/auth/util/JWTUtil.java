package com.blinkstay.auth.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.List;

@Component
public class JWTUtil {
    @Value("${jwt.signature}")
    private String jwtSignature;

    /**
     * BLINK-15: short-lived; the refresh token keeps the user logged in.
     */
    @Value("${app.jwt.access-ttl:PT15M}")
    private Duration accessTtl;

    private SecretKey secret_key;

    @PostConstruct
    public void assignKey() {
        secret_key = Keys.hmacShaKeyFor(jwtSignature.getBytes(StandardCharsets.UTF_8));
    }
	
    // Passing user.getId().toString() as the subject here
    public String generateToken(String userIdStr, List<String> roles) {
        Date now = new Date();
        return Jwts.builder().subject(userIdStr).claim("roles", roles).issuedAt(now)
                .expiration(new Date(now.getTime() + accessTtl.toMillis())).signWith(secret_key).compact();
    }

    public Claims extractClaims(String token) {
        return Jwts.parser().verifyWith(secret_key).build().parseSignedClaims(token).getPayload();
    }

    // Extracts the UUID string from the subject claim
    public String extractUserId(String token) {
        return extractClaims(token).getSubject();
    }

    // Alias for backward compatibility if needed elsewhere
    public String extractUsername(String token) {
        return extractClaims(token).getSubject();
    }

    public boolean validationToken(String token, UserDetails userDetails) {
        String userIdStr = extractUserId(token);
        return userIdStr.equals(userDetails.getUsername());
    }

    public boolean isExpired(String token) {
        return extractClaims(token).getExpiration().before(new Date());
    }

    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        return extractClaims(token).get("roles", List.class);
    }

    public Date extractExpiry(String token) {
        return extractClaims(token).getExpiration();
    }
}
