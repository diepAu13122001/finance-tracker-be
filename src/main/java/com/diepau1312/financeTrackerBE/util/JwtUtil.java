package com.diepau1312.financeTrackerBE.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expiration-ms}")
    private long expirationMs;

    @Value("${app.jwt.refresh-expiration-ms}")
    private long refreshExpirationMs;

    /** Claim phân biệt refresh token với access token. */
    public static final String TYPE_CLAIM = "typ";
    public static final String TYPE_REFRESH = "refresh";

    // ─── Tạo SecretKey từ string trong config ─────────────────────────────────
    // Gọi mỗi lần thay vì lưu field — tránh vấn đề khi secret chưa được inject
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    // ─── Tạo access token — nhúng email và planId vào claims ──────────────────
    public String generateToken(String email, String planId) {
        return Jwts.builder()
                .subject(email)
                .claim("planId", planId)       // planId dùng cho @RequiresPlan
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    // ─── Refresh token — sống lâu hơn, chỉ dùng để xin access token mới ───────
    public String generateRefreshToken(String email) {
        return Jwts.builder()
                .subject(email)
                .claim(TYPE_CLAIM, TYPE_REFRESH)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + refreshExpirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    public boolean isRefreshToken(Claims claims) {
        return TYPE_REFRESH.equals(claims.get(TYPE_CLAIM, String.class));
    }

    // ─── Đọc toàn bộ claims từ token ──────────────────────────────────────────
    public Claims extractClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    // ─── Các helper methods đọc từng field ────────────────────────────────────
    public String extractEmail(String token) {
        return extractClaims(token).getSubject();
    }

    public String extractPlanId(String token) {
        return extractClaims(token).get("planId", String.class);
    }

    public boolean isTokenExpired(String token) {
        return extractClaims(token).getExpiration().before(new Date());
    }

    public boolean isTokenValid(String token, String email) {
        return extractEmail(token).equals(email) && !isTokenExpired(token);
    }
}