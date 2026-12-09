package com.library.userservice.membership;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class AdminMembershipPackageClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final JsonMapper mapper;
    private final String baseUrl;

    public AdminMembershipPackageClient(JsonMapper mapper, @Value("${app.membership.purchase.admin-base-url:}") String baseUrl) {
        this.mapper = mapper;
        this.baseUrl = baseUrl;
    }

    public PackageTerms fetch(String packageId) {
        var reply = request(packageId);
        var body = parse(reply);
        var success = body.path("success");
        var code = body.path("messageCode");
        var data = body.path("data");
        if (!success.isBoolean() || !code.isString() || !body.path("message").isString()) throw unavailable();
        if (reply.statusCode() == 404 && !success.booleanValue() && data.isNull()
                && "MEMBERSHIP_PACKAGE_NOT_FOUND".equals(code.stringValue())) {
            throw new ApplicationException(ErrorCode.MEMBERSHIP_PACKAGE_NOT_FOUND);
        }
        var id = data.path("packageId");
        var price = data.path("price");
        var duration = data.path("durationDays");
        var active = data.path("active");
        if (reply.statusCode() != 200 || !success.booleanValue()
                || !id.isString() || !packageId.equals(id.stringValue())
                || !price.isString() || !price.stringValue().matches("[1-9][0-9]{0,18}")
                || !duration.isIntegralNumber() || !duration.canConvertToInt() || duration.intValue() <= 0
                || !active.isBoolean()) {
            throw unavailable();
        }
        try {
            return new PackageTerms(Long.parseLong(price.stringValue()), duration.intValue(), active.booleanValue());
        } catch (NumberFormatException exception) {
            throw unavailable();
        }
    }

    private HttpResponse<String> request(String packageId) {
        HttpRequest request;
        try {
            var base = URI.create(baseUrl);
            if (!("http".equalsIgnoreCase(base.getScheme()) || "https".equalsIgnoreCase(base.getScheme()))
                    || base.getHost() == null || base.getRawUserInfo() != null
                    || base.getRawQuery() != null || base.getRawFragment() != null) {
                throw unavailable();
            }
            String segment = UriUtils.encodePathSegment(packageId, StandardCharsets.UTF_8);
            if (".".equals(segment) || "..".equals(segment)) segment = segment.replace(".", "%2E");
            var url = URI.create(base.toASCIIString().replaceAll("/+$", "")
                    + "/api/v1/internal/membership-packages/" + segment);
            request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(3))
                    .header("Accept", "application/json").GET().build();
        } catch (IllegalArgumentException exception) {
            throw unavailable();
        }
        var response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        try {
            return response.get(3, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            response.cancel(true);
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (TimeoutException exception) {
            response.cancel(true);
            throw unavailable();
        } catch (ExecutionException exception) {
            throw unavailable();
        }
    }

    private JsonNode parse(HttpResponse<String> reply) {
        try {
            var body = mapper.readTree(reply.body());
            if (body == null) throw unavailable();
            return body;
        } catch (JacksonException exception) {
            throw unavailable();
        }
    }

    private static ApplicationException unavailable() {
        return new ApplicationException(ErrorCode.SERVICE_UNAVAILABLE);
    }

    @PreDestroy
    void close() {
        http.close();
    }

    public record PackageTerms(long price, int durationDays, boolean active) {}
}
