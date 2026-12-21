package com.otms.attendance.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            try {
                Claims claims = jwtService.parseToken(token);
                String username = claims.getSubject();
                String role = claims.get("role", String.class);
                String userId = claims.get("userId", String.class);
                String fullName = claims.get("fullName", String.class);
                String tenantId = claims.get("tenantId", String.class);
                if (tenantId == null || tenantId.isBlank()) tenantId = "TNT-DEFAULT";

                String normalized = role != null ? role.trim().toUpperCase() : "ADMIN";
                List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                if ("SUPER_ADMIN".equals(normalized) || "PLATFORM_OWNER".equals(normalized)) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
                    authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                } else {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + normalized));
                }

                AuthPrincipal principal = new AuthPrincipal(userId, username, fullName, role, tenantId);
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }

    public record AuthPrincipal(String userId, String username, String fullName, String role, String tenantId) {
        public AuthPrincipal(String userId, String username, String fullName, String role) {
            this(userId, username, fullName, role, "TNT-DEFAULT");
        }

        public boolean isSuperAdmin() {
            return role != null && ("super_admin".equalsIgnoreCase(role) || "platform_owner".equalsIgnoreCase(role));
        }
    }
}
