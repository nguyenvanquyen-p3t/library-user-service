package com.library.userservice.security;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.IntrospectionErrorFormatter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class SecurityErrorWriter {
    private final JsonMapper mapper;
    public SecurityErrorWriter(JsonMapper mapper) { this.mapper = mapper; }

    public void write(HttpServletResponse response, ErrorCode code) throws IOException {
        write(response, code, "Bearer");
    }

    void apiKey(HttpServletResponse response, ErrorCode code) throws IOException {
        write(response, code, IntrospectionErrorFormatter.API_KEY_CHALLENGE);
    }

    void introspection(HttpServletResponse response, IntrospectionErrorFormatter.Reason reason) throws IOException {
        var error = IntrospectionErrorFormatter.format(reason);
        response.setStatus(error.getStatusCode().value());
        error.getHeaders().forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));
        response.getWriter().write(mapper.writeValueAsString(error.getBody()));
    }

    private void write(HttpServletResponse response, ErrorCode code, String challenge) throws IOException {
        response.setStatus(code.status());
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        if (code.status() == 401) response.setHeader("WWW-Authenticate", challenge);
        response.getWriter().write(mapper.writeValueAsString(ApiResponse.failure(code, null)));
    }
}
