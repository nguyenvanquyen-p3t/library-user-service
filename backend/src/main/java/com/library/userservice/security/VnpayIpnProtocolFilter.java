package com.library.userservice.security;

import com.library.userservice.wallet.dto.VnpayIpnResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/** Chặn cả HEAD trước controller để GET ngầm của MVC không ghi có. */
public class VnpayIpnProtocolFilter extends OncePerRequestFilter {
    private final JsonMapper mapper;
    public VnpayIpnProtocolFilter(JsonMapper mapper) { this.mapper = mapper; }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/json");
        if (!"GET".equals(request.getMethod())) {
            response.setStatus(405); response.setHeader("Allow", "GET");
            if (!"HEAD".equals(request.getMethod()))
                response.getWriter().write(mapper.writeValueAsString(new VnpayIpnResponse("99", "Method not allowed")));
            return;
        }
        chain.doFilter(request, response);
    }
}
