package com.otms.employeeportal.security;

import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private final JwtService jwtService;
    private final EmployeeAccountRepository accountRepository;

    public JwtAuthFilter(JwtService jwtService, EmployeeAccountRepository accountRepository) {
        this.jwtService = jwtService;
        this.accountRepository = accountRepository;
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
                String role = claims.get("role", String.class);
                String normalizedRole = role != null ? role.trim().toUpperCase() : "";
                String tenantId = claims.get("tenantId", String.class);
                if (tenantId == null || tenantId.isBlank()) tenantId = "TNT-DEFAULT";

                if ("EMPLOYEE".equals(normalizedRole)) {
                    Long accountId = claims.get("accountId", Number.class).longValue();
                    EmployeeAccount acc = accountRepository.findById(accountId).orElse(null);
                    if (acc != null && "ACTIVE".equalsIgnoreCase(acc.getAccountStatus())) {
                        String fullName = claims.get("fullName", String.class);
                        AuthPrincipal principal = new AuthPrincipal(
                                "EMPLOYEE",
                                acc.getTenantId(),
                                acc.getId(),
                                acc.getExternalEmployeeId(),
                                acc.getEmployeeCode(),
                                fullName,
                                "EMPLOYEE"
                        );
                        var auth = new UsernamePasswordAuthenticationToken(
                                principal,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
                        );
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    } else {
                        SecurityContextHolder.clearContext();
                    }
                } else if ("ADMIN".equals(normalizedRole) || "SUPER_ADMIN".equals(normalizedRole) || "PLATFORM_OWNER".equals(normalizedRole)) {
                    String username = claims.getSubject();
                    String userId = claims.get("userId", String.class);
                    String fullName = claims.get("fullName", String.class);
                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                    authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                    if (!"ADMIN".equals(normalizedRole)) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
                    }
                    AuthPrincipal principal = new AuthPrincipal(
                            "ADMIN",
                            tenantId,
                            null,
                            userId,
                            username,
                            fullName,
                            normalizedRole
                    );
                    var auth = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
                log.debug("JWT parse failed: {}", ignored.getMessage());
            }
        }

        filterChain.doFilter(request, response);
    }

    public record AuthPrincipal(
            String principalType,
            String tenantId,
            Long accountId,
            String externalId,
            String subjectCode,
            String fullName,
            String role
    ) {
        public boolean isEmployee() {
            return "EMPLOYEE".equalsIgnoreCase(principalType);
        }

        public boolean isAdmin() {
            return "ADMIN".equalsIgnoreCase(principalType);
        }

        public boolean isSuperAdmin() {
            return isAdmin() && role != null && ("SUPER_ADMIN".equalsIgnoreCase(role) || "PLATFORM_OWNER".equalsIgnoreCase(role));
        }
    }
}
