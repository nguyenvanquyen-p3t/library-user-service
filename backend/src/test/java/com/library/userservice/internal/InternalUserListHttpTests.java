package com.library.userservice.internal;

import com.library.userservice.security.InternalServiceTestKeys;
import com.library.userservice.internal.dto.InternalUserPage;
import com.library.userservice.internal.service.InternalUserListService;
import com.library.userservice.security.UserAccessTokenService;
import com.library.userservice.security.UserSessionAuthenticator;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = InternalUserHttpTests.Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.config.import=", "debug=false"})
class InternalUserListHttpTests extends InternalServiceTestKeys {
    @Autowired InternalUserListService users;
    @Autowired UserAccessTokenService tokens;
    @Autowired UserSessionAuthenticator sessions;
    @Autowired JsonMapper mapper;
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach void setup() { reset(users, tokens, sessions); }

    @Test void defaultsAndIgnoredIdentityHeaders() throws Exception {
        when(users.list(null, null, 0, 20)).thenReturn(new InternalUserPage(List.of(), 0, 20, 0));
        var data = send("GET", "", 200, "USER_LIST_SUCCESS").path("data");
        assertThat(data.size()).isEqualTo(4);
        assertThat(data.path("items").toString()).isEqualTo("[]");
        assertThat(data.path("totalElements").asLong()).isZero();
        assertThat(data.path("page").asInt()).isZero();
        assertThat(data.path("size").asInt()).isEqualTo(20);
        verify(users).list(null, null, 0, 20);
        verifyNoInteractions(tokens, sessions);
    }

    @Test void rejectsInvalidFiltersBeforeQuerying() throws Exception {
        invalid("keyword", "%00", "INVALID_FORMAT");
        for (var value : List.of("OTHER", "vip", "")) invalid("membershipTier", value, "INVALID_VALUE");
        for (var value : List.of("0", "-1", "101")) invalid("size", value, "OUT_OF_RANGE");
        invalid("page", "-1", "OUT_OF_RANGE");
        invalid("page", "2147483648", "TYPE_MISMATCH");
        invalid("size", "abc", "TYPE_MISMATCH");
        verifyNoInteractions(users);
    }

    @Test void rejectsWritesAndMapsFailuresWithoutDetails() throws Exception {
        for (var method : List.of("POST", "PUT", "PATCH", "DELETE"))
            send(method, "", 405, "METHOD_NOT_ALLOWED");
        verifyNoInteractions(users);
        when(users.list(null, null, 0, 20)).thenThrow(new DataAccessResourceFailureException("private-fixture"))
                .thenThrow(new IllegalStateException("private-fixture"));
        send("GET", "", 503, "SERVICE_UNAVAILABLE");
        send("GET", "", 500, "INTERNAL_ERROR");
    }

    private void invalid(String field, String value, String code) throws Exception {
        var error = send("GET", "?" + field + "=" + value, 400, "VALIDATION_ERROR").at("/data/errors/0");
        assertThat(error.path("field").asText()).isEqualTo(field);
        assertThat(error.path("code").asText()).isEqualTo(code);
    }

    private JsonNode send(String method, String query, int status, String code) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/internal/users" + query)).header(KEY_HEADER, ADMIN_KEY)
                .header("Authorization", "Bearer invalid").header("X-Admin-Access-Token", "ignored")
                .method(method, HttpRequest.BodyPublishers.noBody()).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        if (status == 405) assertThat(response.headers().firstValue("Allow").orElse("")).contains("GET");
        assertThat(response.body()).doesNotContain("private-fixture", "Exception");
        var body = mapper.readTree(response.body());
        assertThat(body.path("messageCode").asText()).isEqualTo(code);
        assertThat(body.path("success").asBoolean()).isEqualTo(status == 200);
        if (status >= 500) assertThat(body.path("data").isNull()).isTrue();
        return body;
    }
}
