package com.g105.prms_backend.config;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.security.Key;
import java.util.Date;
@Component
public class JwtUtil {
    @Value("${jwt.secret}")  private String secret;
    @Value("${jwt.expiration}") private long expiration;
    private Key key() { return Keys.hmacShaKeyFor(secret.getBytes()); }
    public String generateToken(String username, String role, String staffId, String fullName) {
        return Jwts.builder().setSubject(username)
            .claim("role", role).claim("staffId", staffId).claim("fullName", fullName)
            .setIssuedAt(new Date())
            .setExpiration(new Date(System.currentTimeMillis() + expiration))
            .signWith(key(), SignatureAlgorithm.HS256).compact();
    }
    public Claims extractClaims(String token) {
        return Jwts.parserBuilder().setSigningKey(key()).build().parseClaimsJws(token).getBody();
    }
    public String extractUsername(String token) { return extractClaims(token).getSubject(); }
    public boolean validateToken(String token) {
        try { extractClaims(token); return true; } catch (JwtException e) { return false; }
    }
}
