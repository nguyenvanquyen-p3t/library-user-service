package com.library.userservice.common.exception;

import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Lỗi riêng của introspection theo hợp đồng LibHub. */
public final class IntrospectionErrorFormatter {
    public static final String API_KEY_CHALLENGE = "ApiKey realm=\"libhub-internal\"";
    private IntrospectionErrorFormatter() {}

    public enum Reason {
        INVALID_CLIENT(401, "invalid_client"),
        INSUFFICIENT_SCOPE(403, "insufficient_scope"), INVALID_REQUEST(400, "invalid_request"),
        METHOD_NOT_ALLOWED(405, "invalid_request"), UNSUPPORTED_MEDIA_TYPE(415, "invalid_request"),
        UNAVAILABLE(503, "temporarily_unavailable"), INTERNAL_ERROR(500, "server_error");

        private final int status;
        private final String error;
        Reason(int status, String error) { this.status = status; this.error = error; }
    }

    public static ResponseEntity<Object> format(Reason reason) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setCacheControl("no-store");
        if (reason.status == 401) headers.set(HttpHeaders.WWW_AUTHENTICATE, API_KEY_CHALLENGE);
        if (reason.status == 405) headers.set(HttpHeaders.ALLOW, "POST");
        return new ResponseEntity<>(Map.of("error", reason.error),
                headers, HttpStatusCode.valueOf(reason.status));
    }
}
