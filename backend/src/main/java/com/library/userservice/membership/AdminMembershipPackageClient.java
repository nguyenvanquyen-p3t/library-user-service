package com.library.userservice.membership;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.security.InternalApiKeyAuthenticator;
import com.library.userservice.security.InternalApiKeyProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.net.ssl.SSLParameters;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class AdminMembershipPackageClient {
    private final HttpClient http;
    private final JsonMapper mapper;
    private final String baseUrl;
    private final String key;

    @Bean
    static HttpClient adminHttpClient() {
        var tls = new SSLParameters();
        tls.setProtocols(new String[] {"TLSv1.3", "TLSv1.2"});
        return HttpClient.newBuilder().sslParameters(tls).connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    public AdminMembershipPackageClient(JsonMapper mapper, @Value("${app.membership.purchase.admin-base-url:}") String baseUrl,
            InternalApiKeyProperties keys, HttpClient adminHttpClient) {
        this.mapper = mapper;
        this.http = adminHttpClient;
        this.key = keys.userToAdmin();
        this.baseUrl = validateBaseUrl(baseUrl);
    }

    private static String validateBaseUrl(String url) {
        if (url.isBlank()) return "";
        try {
            var base = URI.create(url);
            if ("https".equalsIgnoreCase(base.getScheme()) && base.getHost() != null
                    && base.getRawUserInfo() == null && base.getRawQuery() == null && base.getRawFragment() == null)
                return base.toASCIIString().replaceAll("/+$", "");
        } catch (IllegalArgumentException ignored) {
            // Không đưa URL cấu hình vào thông báo lỗi.
        }
        throw new IllegalStateException("ADMIN_SERVICE_BASE_URL phải là URL HTTPS hợp lệ");
    }

    public PackageTerms fetchVip() {
        var reply = request();
        var body = parse(reply);
        var success = body.path("success");
        if (reply.statusCode() == 404 && success.isBoolean() && !success.booleanValue()
                && body.path("errorCode").isString() && "PACKAGE_NOT_FOUND".equals(body.path("errorCode").stringValue()))
            throw new ApplicationException(ErrorCode.MEMBERSHIP_PACKAGE_NOT_FOUND);

        var data = body.path("data");
        var tier = data.path("membershipTier");
        var price = data.path("price");
        var duration = data.path("durationDays");
        if (reply.statusCode() != 200 || !success.isBoolean() || !success.booleanValue()
                || !tier.isString() || !"VIP".equals(tier.stringValue())
                || !price.isIntegralNumber() || !price.canConvertToLong() || price.longValue() < 0
                || !duration.isIntegralNumber() || !duration.canConvertToInt()
                || duration.intValue() < 1 || duration.intValue() > 365)
            throw unavailable();

        return new PackageTerms(price.longValue(), duration.intValue());
    }

    private HttpResponse<String> request() {
        HttpRequest request;
        try {
            if (baseUrl.isEmpty() || key == null || key.isBlank()) throw unavailable();
            var url = URI.create(baseUrl + "/api/v1/admin/packages/VIP");
            request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(3))
                    .header(InternalApiKeyAuthenticator.HEADER, key)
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

    public record PackageTerms(long price, int durationDays) {}
}
