package com.ridehailing.ridehailinglogistics.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtTokenService tokenService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String uri = request.getRequestURI();
        // Bỏ qua xác thực JWT cho các API công khai: Auth, Health, Actuator, WebSocket
        if (uri.startsWith("/api/v1/auth/")
                || uri.startsWith("/api/auth/")
                || uri.startsWith("/api/v1/health")
                || uri.startsWith("/actuator/")
                || uri.startsWith("/ws/")
                || uri.equals("/")
                || uri.startsWith("/index.html")
                || uri.startsWith("/static/")) {
            return true;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            writeUnauthorized(response, "Thiếu hoặc sai định dạng Authorization header");
            return false;
        }

        String token = header.substring(7).trim();
        if (!tokenService.verifyToken(token)) {
            writeUnauthorized(response, "Token không hợp lệ hoặc đã hết hạn");
            return false;
        }

        try {
            Claims claims = tokenService.parseToken(token);
            Object uidObj = claims.get("userId");
            Long userId = (uidObj instanceof Number) ? ((Number) uidObj).longValue() : null;
            request.setAttribute("userId", userId);
            request.setAttribute("username", claims.getSubject());
            request.setAttribute("role", claims.get("role", String.class));
        } catch (Exception ignored) {
        }
        return true;
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"success\":false,\"message\":\"" + message + "\"}");
    }
}