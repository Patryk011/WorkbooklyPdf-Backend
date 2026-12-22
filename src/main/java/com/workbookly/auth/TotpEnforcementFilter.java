package com.workbookly.auth;

import com.workbookly.common.GlobalExceptionHandler;
import com.workbookly.common.ProblemCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

public class TotpEnforcementFilter extends OncePerRequestFilter {

    private final JsonMapper jsonMapper;

    public TotpEnforcementFilter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            if (user.fullyAuthenticated() && user.isTotpSetupRequired() && !isAllowedWithoutTotp(request.getRequestURI())) {
                ProblemDetail problem = GlobalExceptionHandler.buildProblemDetail(
                        HttpStatus.FORBIDDEN,
                        ProblemCode.FORBIDDEN,
                        "Admin account must enable 2FA before accessing this endpoint",
                        null
                );
                response.setStatus(HttpStatus.FORBIDDEN.value());
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                jsonMapper.writeValue(response.getOutputStream(), problem);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isAllowedWithoutTotp(String uri) {
        if (!uri.startsWith("/api/")) {
            return true;
        }
        return uri.equals("/api/me")
                || uri.startsWith("/api/me/totp/")
                || uri.startsWith("/api/auth/")
                || uri.startsWith("/api/files/");
    }
}
