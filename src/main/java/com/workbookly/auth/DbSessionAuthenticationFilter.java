package com.workbookly.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class DbSessionAuthenticationFilter extends OncePerRequestFilter {

    public static final String PRE_AUTH_AUTHORITY = "ROLE_PRE_AUTH_TOTP";

    private final SessionService sessionService;

    public DbSessionAuthenticationFilter(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (request.getRequestURI().startsWith("/api/")) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
        }
        String rawToken = extractSessionCookie(request);
        if (rawToken != null) {
            sessionService.resolveSession(rawToken).ifPresent(user -> {
                String authority = user.fullyAuthenticated()
                        ? "ROLE_" + user.role().name()
                        : PRE_AUTH_AUTHORITY;
                var authentication = new UsernamePasswordAuthenticationToken(
                        user,
                        null,
                        List.of(new SimpleGrantedAuthority(authority))
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
                MDC.put("userId", user.id().toString());
            });
        }
        filterChain.doFilter(request, response);
    }

    private String extractSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String target = sessionService.cookieName();
        for (Cookie cookie : cookies) {
            if (target.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
