package com.library.userservice.security;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.common.exception.IntrospectionErrorFormatter.Reason;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public final class InternalApiKeyAuthenticationFilter extends OncePerRequestFilter {
    public static final String CALLER = "verifiedInternalService";
    private final InternalApiKeyAuthenticator keys;
    private final SecurityErrorWriter errors;

    public InternalApiKeyAuthenticationFilter(InternalApiKeyAuthenticator keys, SecurityErrorWriter errors) {
        this.keys = keys;
        this.errors = errors;
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var rule = InternalApiAccessPolicy.match(request);
        if (rule != null && !rule.method().equals(request.getMethod())) {
            response.setHeader("Allow", rule.method());
            errors.write(response, ErrorCode.METHOD_NOT_ALLOWED);
            return;
        }
        InternalService caller;
        try {
            caller = keys.authenticate(request.getHeaders(InternalApiKeyAuthenticator.HEADER));
        } catch (ApplicationException invalid) {
            if (rule == InternalApiAccessPolicy.INTROSPECTION) errors.introspection(response, Reason.INVALID_CLIENT);
            else errors.apiKey(response, invalid.code());
            return;
        }
        if (rule == null || !rule.permits(caller)) {
            if (rule == InternalApiAccessPolicy.INTROSPECTION) errors.introspection(response, Reason.INSUFFICIENT_SCOPE);
            else errors.write(response, ErrorCode.ACCESS_DENIED);
            return;
        }

        // Hai PATCH thay principal bằng actor. Giữ riêng service đã xác minh cho audit sau commit.
        request.setAttribute(CALLER, caller);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(caller, null, List.of()));
        SecurityContextHolder.setContext(context);
        chain.doFilter(request, response);
    }
}
