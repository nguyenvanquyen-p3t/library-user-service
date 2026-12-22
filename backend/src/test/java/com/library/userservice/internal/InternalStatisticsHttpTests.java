package com.library.userservice.internal;

import com.library.userservice.security.InternalServiceTestKeys;
import com.library.userservice.internal.service.InternalStatisticsService;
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
class InternalStatisticsHttpTests extends InternalServiceTestKeys {
    private static final List<String> PATHS = List.of("users", "membership-revenue");
    private static final String QUERY = "?from=2026-12-16&to=2026-12-16&granularity=HOUR";
    @Autowired InternalStatisticsService stats;
    @Autowired UserAccessTokenService tokens;
    @Autowired UserSessionAuthenticator sessions;
    @Autowired JsonMapper mapper;
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach void setup() { reset(stats, tokens, sessions); }

    @Test void collectsMissingAndMalformedFieldsBeforeQuerying() throws Exception {
        for (var path : PATHS) {
            invalid(path, "", "from:REQUIRED", "to:REQUIRED", "granularity:REQUIRED");
            invalid(path, "?to=2026-12-16&granularity=HOUR", "from:REQUIRED");
            invalid(path, "?from=2026-12-16&granularity=HOUR", "to:REQUIRED");
            invalid(path, "?from=2026-12-16&to=2026-12-16", "granularity:REQUIRED");
            invalid(path, "?from=&to=%20&granularity=", "from:INVALID_FORMAT", "to:INVALID_FORMAT", "granularity:INVALID_VALUE");
            invalid(path, QUERY.replace("HOUR", "hour"), "granularity:INVALID_VALUE");
            invalid(path, QUERY.replace("HOUR", "DAY"), "to:INVALID_VALUE");
            invalid(path, QUERY.replace("to=2026-12-16", "to=2026-12-15"), "to:INVALID_VALUE");
            invalid(path, QUERY.replace("12-16", "12-17"), "from:OUT_OF_RANGE");
            invalid(path, QUERY + "&from=2026-12-16&to=2026-12-16&granularity=HOUR",
                    "from:INVALID_VALUE", "to:INVALID_VALUE", "granularity:INVALID_VALUE");
        }
        verifyNoInteractions(stats);
    }

    @Test void authorizesOnlyApprovedPathsAndIgnoresIdentityHeaders() throws Exception {
        send("GET", "users" + QUERY, 200, "USER_STATISTICS_SUCCESS");
        send("GET", "membership-revenue" + QUERY, 200, "MEMBERSHIP_REVENUE_STATISTICS_SUCCESS");
        var period = StatisticsPeriodTests.period("2026-12-16", "2026-12-16", "HOUR");
        verify(stats).users(period);
        verify(stats).revenue(period);
        verifyNoInteractions(tokens, sessions);
        send("GET", "other" + QUERY, 403, "ACCESS_DENIED");
    }

    @Test void rejectsWritesAndMapsFailures() throws Exception {
        for (var path : PATHS)
            for (var method : List.of("POST", "PUT", "PATCH", "DELETE"))
                send(method, path, 405, "METHOD_NOT_ALLOWED");
        verifyNoInteractions(stats);
        when(stats.users(any())).thenThrow(new DataAccessResourceFailureException("private-fixture"))
                .thenThrow(new IllegalStateException("private-fixture"));
        when(stats.revenue(any())).thenThrow(new DataAccessResourceFailureException("private-fixture"))
                .thenThrow(new IllegalStateException("private-fixture"));
        for (var path : PATHS) {
            send("GET", path + QUERY, 503, "SERVICE_UNAVAILABLE");
            send("GET", path + QUERY, 500, "INTERNAL_ERROR");
        }
    }

    private void invalid(String path, String query, String... errors) throws Exception {
        var fields = send("GET", path + query, 400, "VALIDATION_ERROR").at("/data/errors");
        assertThat(fields.values()).extracting(e -> e.path("field").asText() + ":" + e.path("code").asText())
                .containsExactlyInAnyOrder(errors);
    }

    private JsonNode send(String method, String path, int status, String code) throws Exception {
        var uri = URI.create("http://localhost:" + port + "/api/v1/internal/stats/" + path);
        var request = HttpRequest.newBuilder(uri).header(KEY_HEADER, ADMIN_KEY).header("Authorization", "invalid")
                .header("X-Admin-Access-Token", "ignored").method(method, HttpRequest.BodyPublishers.noBody()).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        if (status != 401) assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        if (status == 405) assertThat(response.headers().firstValue("Allow").orElse("")).contains("GET");
        assertThat(response.body()).doesNotContain("private-fixture", "Exception");
        var body = mapper.readTree(response.body());
        assertThat(body.path("messageCode").asText()).isEqualTo(code);
        assertThat(body.path("success").asBoolean()).isEqualTo(status == 200);
        return body;
    }
}
