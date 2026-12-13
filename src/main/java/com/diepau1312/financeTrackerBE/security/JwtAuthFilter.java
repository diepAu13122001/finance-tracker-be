package com.diepau1312.financeTrackerBE.security;

import com.diepau1312.financeTrackerBE.util.JwtUtil;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    private static boolean isPublicPath(String uri) {
        return uri.startsWith("/api/auth/") || uri.startsWith("/api/webhooks/")
                || uri.startsWith("/swagger-ui") || uri.startsWith("/v3/api-docs")
                || uri.equals("/actuator/health");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // Đọc header Authorization
        final String authHeader = request.getHeader("Authorization");

        // Không có token hoặc không đúng format → bỏ qua, tiếp tục filter chain
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Cắt bỏ "Bearer " lấy token thật
        final String token = authHeader.substring(7);

        try {
            final var claims    = jwtUtil.extractClaims(token);
            // Refresh token không được dùng thay access token
            if (jwtUtil.isRefreshToken(claims)) {
                filterChain.doFilter(request, response);
                return;
            }
            final String email  = claims.getSubject();
            final String planId = claims.get("planId", String.class);

            // Chỉ set authentication nếu chưa có trong context
            if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {

                // Dùng planId làm authority — @RequiresPlan sẽ đọc từ đây
                var authorities = List.of(new SimpleGrantedAuthority("PLAN_" + planId));
                // PLAN_FREE, PLAN_PLUS, hoặc PLAN_PREMIUM

                var authentication = new UsernamePasswordAuthenticationToken(
                        email,       // principal — ai đang đăng nhập
                        null,        // credentials — không cần password nữa
                        authorities  // quyền hạn
                );

                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        } catch (JwtException | IllegalArgumentException e) {
            // Token không hợp lệ hoặc đã hết hạn. Endpoint công khai (đăng nhập, làm mới token,
            // webhook) vẫn cho qua; endpoint cần đăng nhập trả 401 để frontend làm mới token
            // hoặc đăng xuất (mặc định Spring trả 403 không có body → frontend không phân biệt được).
            if (!isPublicPath(request.getRequestURI())) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"error\":\"TOKEN_EXPIRED\",\"message\":\"Phiên đăng nhập đã hết hạn\"}");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }
}