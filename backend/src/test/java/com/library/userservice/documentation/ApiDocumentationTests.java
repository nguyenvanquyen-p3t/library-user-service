package com.library.userservice.documentation;

import com.library.userservice.security.InternalServiceTestKeys;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashSet;
import java.util.Set;

import com.library.userservice.config.DocumentationSecurityConfiguration;
import com.library.userservice.config.OpenApiConfiguration;
import com.library.userservice.config.JsonConfiguration;
import com.library.userservice.config.ApiSecurityConfiguration;
import com.library.userservice.security.SecurityErrorWriter;
import com.library.userservice.security.UserAccessTokenService;
import com.library.userservice.security.UserSessionAuthenticator;
import org.springframework.context.annotation.Bean;
import com.library.userservice.common.exception.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = ApiDocumentationTests.DocumentationApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.config.location=classpath:/application.yml",
                "spring.config.import=",
                "debug=false",
                "spring.security.user.name=documentation-test",
                "spring.security.user.password=documentation-test-only"
        })
class ApiDocumentationTests extends InternalServiceTestKeys {

    @Configuration(proxyBeanMethods = false)
    @TestComponent
    @EnableAutoConfiguration(excludeName = {
            "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
            "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
            "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration"
    })
    @Import({OpenApiConfiguration.class, DocumentationSecurityConfiguration.class, ApiSecurityConfiguration.class,
            SecurityErrorWriter.class, JsonConfiguration.class, ApiExceptionHandler.class})
    static class DocumentationApplication {
        @Bean com.library.userservice.security.AdminActorAuthenticator adminActors() { return org.mockito.Mockito.mock(com.library.userservice.security.AdminActorAuthenticator.class); }
        @Bean UserAccessTokenService tokens() { return org.mockito.Mockito.mock(UserAccessTokenService.class); }
        @Bean UserSessionAuthenticator sessions() { return org.mockito.Mockito.mock(UserSessionAuthenticator.class); }
    }

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void documentsInternalKeyAndActorAuthenticationErrors() throws Exception {
        var document = mapper.readTree(get("/v3/api-docs").body());
        var responses = document.at("/components/responses");
        String challenge = "ApiKey realm=\"libhub-internal\"";
        var service = responses.path("GetInternalUserError401");
        assertThat(service.at("/headers/WWW-Authenticate/schema/enum/0").asText()).isEqualTo(challenge);
        assertThat(mapper.treeToValue(service.at("/content/application~1json/schema/allOf/1/properties/messageCode/enum"),
                String[].class)).containsExactlyInAnyOrder("AUTHENTICATION_REQUIRED", "INTERNAL_API_KEY_INVALID");
        var admin = responses.path("InternalAdminError401");
        assertThat(mapper.treeToValue(admin.at("/headers/WWW-Authenticate/schema/enum"), String[].class))
                .containsExactlyInAnyOrder(challenge, "Bearer");
        assertThat(mapper.treeToValue(document.at("/components/schemas/InternalError401/properties/messageCode/enum"),
                String[].class)).containsExactlyInAnyOrder("AUTHENTICATION_REQUIRED", "INTERNAL_API_KEY_INVALID", "ADMIN_ACTOR_INVALID");
        for (String action : new String[]{"status", "membership"}) {
            assertThat(document.at("/paths/~1api~1v1~1internal~1users~1{id}~1" + action + "/patch/responses/401/$ref").asText())
                    .isEqualTo("#/components/responses/InternalAdminError401");
        }
        var introspection = document.at("/paths/~1api~1v1~1internal~1oauth2~1introspect/post/responses");
        assertThat(introspection.at("/401/headers/WWW-Authenticate/schema/enum/0").asText()).isEqualTo(challenge);
        assertThat(introspection.at("/401/content/application~1json/schema/properties/error/enum/0").asText()).isEqualTo("invalid_client");
        assertThat(introspection.at("/403/content/application~1json/schema/properties/error/enum/0").asText()).isEqualTo("insufficient_scope");
        assertThat(introspection.at("/403/headers").has("WWW-Authenticate")).isFalse();
        assertThat(introspection.at("/503/headers").has("WWW-Authenticate")).isFalse();
    }

    @Test void documentsBothStatisticsReportsAndTheirFutureIntervals() throws Exception {
        var document = mapper.readTree(get("/v3/api-docs").body());
        var schemas = document.at("/components/schemas");
        for (var path : new String[]{"users", "membership-revenue"}) {
            boolean users = path.equals("users");
            var operation = document.path("paths").path("/api/v1/internal/stats/" + path).path("get");
            assertThat(operation.path("operationId").asText()).isEqualTo(users
                    ? "getInternalUserStatistics" : "getInternalMembershipRevenueStatistics");
            assertThat(operation.path("x-required-service-permission").asText()).isEqualTo("stats:" + path + ":read");
            assertThat(operation.at("/security/0").has("InternalApiKey")).isTrue();
            assertThat(operation.at("/security/0").has("AdminAccessToken")).isFalse();
            assertThat(operation.has("requestBody")).isFalse();
            var names = new HashSet<String>();
            for (var parameter : operation.path("parameters")) {
                var query = document.at(parameter.path("$ref").asText().substring(1));
                assertThat(query.path("required").asBoolean()).isTrue();
                assertThat(query.path("in").asText()).isEqualTo("query");
                names.add(query.path("name").asText());
            }
            assertThat(names).containsExactlyInAnyOrder("from", "to", "granularity");
            for (String status : new String[]{"200","400","401","403","405","500","503"}) {
                var response = operation.path("responses").path(status);
                if (response.has("$ref")) response = document.at(response.path("$ref").asText().substring(1));
                assertThat(response.at("/headers/Cache-Control/schema/enum/0").asText()).isEqualTo("no-store");
            }
            var schema = users ? "UserStatistics" : "MembershipRevenueStatistics";
            assertThat(operation.at("/responses/200/content/application~1json/schema/$ref").asText())
                    .isEqualTo("#/components/schemas/" + schema + "Response");
            var item = schemas.path(schema + "Item");
            assertThat(item.at("/properties/isFuture/type").asText()).isEqualTo("boolean");
            assertThat(item.path("properties").path(users ? "newUsers" : "successfulOrders").path("nullable").asBoolean()).isTrue();
        }
        assertThat(schemas.at("/UserStatistics/properties/membership/properties/vipPercentage/type").asText()).isEqualTo("number");
        assertThat(schemas.at("/MembershipRevenueStatisticsItem/properties/revenue/nullable").asBoolean()).isTrue();
    }

    @Test void documentsInternalUserListAndServicePermission() throws Exception {
        var document = mapper.readTree(get("/v3/api-docs").body());
        var operation = document.at("/paths/~1api~1v1~1internal~1users/get");
        assertThat(operation.path("operationId").asText()).isEqualTo("listInternalUsers");
        assertThat(operation.path("x-implementation-status").asText()).isEqualTo("IMPLEMENTED");
        assertThat(operation.path("x-required-service-permission").asText()).isEqualTo("users:list");
        assertThat(operation.at("/security/0").has("InternalApiKey")).isTrue();
        assertThat(operation.at("/security/0").has("AdminAccessToken")).isFalse();
        assertThat(operation.path("description").asText()).contains("Internal API Key của Admin", "REPEATABLE_READ");
        assertThat(operation.has("requestBody")).isFalse();
        var params = operation.path("parameters");
        assertThat(params.size()).isEqualTo(4);
        assertThat(params.at("/0/name").asText()).isEqualTo("keyword");
        assertThat(params.at("/1/name").asText()).isEqualTo("membershipTier");
        assertThat(params.at("/1/schema/enum").toString()).isEqualTo("[\"FREE\",\"VIP\"]");
        assertThat(params.at("/2/schema/default").asInt(-1)).isZero();
        assertThat(params.at("/3/schema/default").asInt()).isEqualTo(20);
        assertThat(params.at("/3/schema/maximum").asInt()).isEqualTo(100);
        var schemas = document.at("/components/schemas");
        assertThat(schemas.at("/ListInternalUsersResponse/properties/messageCode/enum/0").asText()).isEqualTo("USER_LIST_SUCCESS");
        assertThat(mapper.treeToValue(schemas.at("/InternalUserPage/required"), String[].class))
                .containsExactlyInAnyOrder("items", "page", "size", "totalElements");
        assertThat(schemas.at("/InternalUserListItem/allOf/0/$ref").asText()).isEqualTo("#/components/schemas/InternalUserSummary");
        assertThat(mapper.treeToValue(schemas.at("/InternalUserListItem/allOf/1/required"), String[].class))
                .containsExactlyInAnyOrder("email", "createdAt");
        for (String status : new String[]{"200", "400", "401", "403", "405", "500", "503"}) {
            var response = operation.path("responses").path(status);
            var resolved = response.has("$ref") ? document.at(response.path("$ref").asText().substring(1)) : response;
            assertThat(resolved.at("/headers/Cache-Control/schema/enum/0").asText()).isEqualTo("no-store");
        }
    }

    @Test void documentsAdminMembershipUpdateAndConditionalExpiry() throws Exception {
        var document = mapper.readTree(get("/v3/api-docs").body());
        var operation = document.at("/paths/~1api~1v1~1internal~1users~1{id}~1membership/patch");
        assertThat(operation.path("operationId").asText()).isEqualTo("updateAdminUserMembership");
        assertThat(operation.path("x-implementation-status").asText()).isEqualTo("IMPLEMENTED");
        var security = operation.path("security").get(0);
        assertThat(security.has("InternalApiKey")).isTrue(); assertThat(security.has("AdminAccessToken")).isTrue();
        assertThat(operation.has("x-required-service-permission")).isFalse();
        assertThat(operation.path("description").asText()).contains("Internal API Key của Admin", "READER", "sau khóa");
        var schemas = document.path("components").path("schemas");
        var request = schemas.path("MembershipUpdateRequest");
        assertThat(request.path("additionalProperties").asBoolean()).isFalse();
        assertThat(request.path("required").toString()).isEqualTo("[\"membershipTier\",\"reason\"]");
        assertThat(request.at("/oneOf/0/properties/vipExpiredAt/enum/0").isNull()).isTrue();
        assertThat(request.at("/oneOf/1/required/0").asText()).isEqualTo("vipExpiredAt");
        assertThat(request.at("/oneOf/1/properties/vipExpiredAt/nullable").asBoolean()).isFalse();
        assertThat(schemas.at("/MembershipUpdateResult/required").toString()).isEqualTo("[\"id\",\"membershipTier\",\"vipExpiredAt\"]");
        assertThat(schemas.at("/MembershipUpdateResult/properties/vipExpiredAt/nullable").asBoolean()).isTrue();
        assertThat(schemas.at("/UpdateUserMembershipResponse/properties/messageCode/enum/0").asText())
                .isEqualTo("USER_MEMBERSHIP_UPDATE_SUCCESS");
        for (var response : operation.path("responses")) {
            var resolved = response.has("$ref") ? document.at(response.path("$ref").asText().substring(1)) : response;
            assertThat(resolved.at("/headers/Cache-Control/schema/enum/0").asText()).isEqualTo("no-store");
        }
    }

    @Test void documentsAdminWalletReadAndBothNotFoundErrors() throws Exception {
        var document = mapper.readTree(get("/v3/api-docs").body());
        var operation = document.at("/paths/~1api~1v1~1internal~1users~1{id}~1wallet/get");
        assertThat(operation.path("operationId").asText()).isEqualTo("getAdminUserWallet");
        assertThat(operation.path("x-implementation-status").asText()).isEqualTo("IMPLEMENTED");
        assertThat(operation.path("security").get(0).has("InternalApiKey")).isTrue();
        assertThat(operation.path("security").get(0).has("AdminAccessToken")).isFalse();
        assertThat(operation.path("description").asText()).contains("Yêu cầu Internal API Key");
        assertThat(operation.has("requestBody")).isFalse();
        assertThat(operation.at("/responses/200/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/GetAdminUserWalletResponse");
        var schemas = document.path("components").path("schemas");
        assertThat(schemas.at("/GetAdminUserWalletResponse/properties/messageCode/enum/0").asText()).isEqualTo("WALLET_GET_SUCCESS");
        assertThat(schemas.at("/InternalUserWalletBalances/required").toString()).isEqualTo("[\"availableBalance\",\"heldBalance\"]");
        assertThat(schemas.at("/InternalUserWalletBalances/properties").size()).isEqualTo(2);
        assertThat(schemas.at("/WalletBalance/type").asText()).isEqualTo("string");
        assertThat(schemas.at("/GetAdminUserWalletNotFoundResponse/allOf/1/properties/messageCode/enum").toString())
                .isEqualTo("[\"USER_NOT_FOUND\",\"WALLET_NOT_FOUND\"]");
        for (var response : operation.path("responses")) {
            var resolved = response.has("$ref") ? document.at(response.path("$ref").asText().substring(1)) : response;
            assertThat(resolved.at("/headers/Cache-Control/schema/enum/0").asText()).isEqualTo("no-store");
        }
    }

    @Test
    void publishesAllImplementedOperationsAndTheirSecurity() throws Exception {
        var result = get("/v3/api-docs");
        assertThat(result.statusCode()).isEqualTo(200);
        var document = mapper.readTree(result.body());
        assertThat(document.path("openapi").asText()).startsWith("3.0.");
        Set<String> operationIds = new HashSet<>();
        int count = 0;
        for (var path : document.path("paths")) {
            for (var operation : path) {
                count++;
                assertThat(operation.path("x-implementation-status").asText()).isEqualTo(
                        Set.of("requestRegistrationCode", "registerLocalUser", "login", "refreshTokens", "logout",
                                "requestPasswordResetCode", "resetPassword", "authenticateWithGoogle", "completeGoogleRegistration",
                                "getMyProfile", "updateMyProfile", "changePassword", "listMySessions",
                                "revokeMyOtherSession", "revokeMyOtherSessions", "introspectUserAccessToken",
                                "getInternalUser", "listInternalUsers", "updateUserStatus", "requestFirstPasswordCode", "setFirstPassword",
                                "getInternalUserStatistics", "getInternalMembershipRevenueStatistics",
                                "listMyWalletTransactions", "holdBorrowDeposit", "releaseBorrowDeposit",
                                "deductBorrowDeposit", "getAdminUserWallet", "updateAdminUserMembership",
                                "createMyWalletTopUp", "getMyWalletTopUp", "receiveVnpayPaymentIpn",
                                "createMyMembershipPurchase", "getMyMembershipPurchase")
                                .contains(operation.path("operationId").asText())
                                ? "IMPLEMENTED" : "DESIGN_ONLY");
                assertThat(operationIds.add(operation.path("operationId").asText())).isTrue();
            }
        }
        assertThat(count).isEqualTo(34);
        var paths = document.path("paths");
        for (String publicPath : new String[]{"/auth/register/request-code", "/auth/register", "/auth/login",
                "/auth/refresh", "/auth/logout", "/auth/forgot-password/request-code", "/auth/reset-password",
                "/auth/google", "/auth/google/register"}) {
            assertThat(paths.path("/api/v1" + publicPath).path("post").path("security").isEmpty()).isTrue();
        }
        assertThat(paths.path("/api/v1/users/me").path("get").path("security").get(0).has("UserAccessToken")).isTrue();
        var issueFirstPasswordCode = paths.path("/api/v1/users/me/password/request-code").path("post");
        var setFirstPassword = paths.path("/api/v1/users/me/password/set").path("post");
        assertThat(issueFirstPasswordCode.path("security").get(0).has("UserAccessToken")).isTrue();
        assertThat(issueFirstPasswordCode.has("requestBody")).isFalse();
        assertThat(setFirstPassword.path("security").get(0).has("UserAccessToken")).isTrue();
        assertThat(setFirstPassword.path("requestBody").path("required").asBoolean()).isTrue();
        assertThat(paths.path("/api/v1/auth/google").path("post").path("responses").path("200")
                .path("content").path("application/json").path("schema").path("oneOf").size()).isEqualTo(3);
        assertThat(paths.path("/api/v1/auth/google/register").path("post").path("responses").path("201")
                .path("headers").path("Cache-Control").path("schema").path("enum").get(0).asText()).isEqualTo("no-store");
        var internalKey = document.at("/components/securitySchemes/InternalApiKey");
        assertThat(internalKey.path("type").asText()).isEqualTo("apiKey");
        assertThat(internalKey.path("in").asText()).isEqualTo("header");
        assertThat(internalKey.path("name").asText()).isEqualTo("X-Internal-Api-Key");
        assertThat(internalKey.path("description").asText()).contains("64 ký tự Hex").doesNotContain("Base64");
        var adminSecurity = paths.path("/api/v1/internal/users/{id}/status").path("patch").path("security");
        assertThat(adminSecurity.size()).isEqualTo(1);
        assertThat(adminSecurity.get(0).has("InternalApiKey")).isTrue();
        assertThat(adminSecurity.get(0).has("AdminAccessToken")).isTrue();
        var internalUser = paths.path("/api/v1/internal/users/{id}").path("get");
        assertThat(internalUser.path("security").get(0).has("InternalApiKey")).isTrue();
        assertThat(internalUser.path("description").asText()).contains("Yêu cầu Internal API Key");
        for (JsonNode response : internalUser.path("responses")) {
            var resolved = response.has("$ref") ? document.at(response.path("$ref").asText().substring(1)) : response;
            assertThat(resolved.path("headers").path("Cache-Control").path("schema").path("enum").get(0).asText()).isEqualTo("no-store");
        }
        var introspection = paths.path("/api/v1/internal/oauth2/introspect").path("post");
        assertThat(introspection.path("security").get(0).has("InternalApiKey")).isTrue();
        assertThat(introspection.path("description").asText()).contains("Yêu cầu Internal API Key");
        assertThat(introspection.path("requestBody").path("content").has("application/x-www-form-urlencoded")).isTrue();
        assertThat(introspection.path("responses").has("401")).isTrue();
        assertThat(introspection.path("responses").has("403")).isTrue();
        for (JsonNode response : introspection.path("responses")) {
            assertThat(response.path("headers").has("Cache-Control")).isTrue();
        }
        var schemas = document.path("components").path("schemas");
        assertThat(schemas.path("ProfilePatchRequest").path("additionalProperties").asBoolean()).isFalse();
        assertThat(schemas.path("ProfilePatchRequest").path("minProperties").asInt()).isEqualTo(1);
        assertThat(schemas.path("UserProfile").path("properties").path("phoneNumber").path("nullable").asBoolean()).isTrue();
        assertThat(schemas.path("TokenPair").path("properties").path("expiresIn").path("enum").get(0).asInt()).isEqualTo(3600);
        assertThat(schemas.path("SessionItem").path("properties").path("clientType").path("enum").get(2).isNull()).isTrue();
        var yaml = get("/v3/api-docs.yaml");
        assertThat(yaml.statusCode()).isEqualTo(200);
        assertThat(yaml.body()).contains("introspectUserAccessToken");
    }

    @Test
    void publishesTopUpIdempotencyEvidenceAndSeparateIpnProtocol() throws Exception {
        var document = mapper.readTree(get("/v3/api-docs").body());
        var create = document.at("/paths/~1api~1v1~1users~1me~1wallet~1top-ups/post");
        assertThat(create.path("operationId").asText()).isEqualTo("createMyWalletTopUp");
        assertThat(create.at("/parameters/0/name").asText()).isEqualTo("Idempotency-Key");
        assertThat(create.at("/parameters/0/required").asBoolean()).isTrue();
        assertThat(create.path("responses").has("201")).isTrue(); assertThat(create.path("responses").has("200")).isTrue();
        assertThat(create.at("/security/0/UserAccessToken").isArray()).isTrue();
        var read = document.at("/paths/~1api~1v1~1users~1me~1wallet~1top-ups~1{topUpId}/get");
        assertThat(read.path("operationId").asText()).isEqualTo("getMyWalletTopUp");
        var ipn = document.at("/paths/~1api~1v1~1payments~1vnpay~1ipn/get");
        assertThat(ipn.path("operationId").asText()).isEqualTo("receiveVnpayPaymentIpn");
        assertThat(ipn.path("security").isEmpty()).isTrue();
        assertThat(ipn.path("description").asText()).contains("HMAC-SHA512", "paidAt", "sau commit");
        assertThat(ipn.at("/responses/405/headers/Allow/schema/enum/0").asText()).isEqualTo("GET");
        assertThat(document.path("paths").has("/api/v1/payments/vnpay/top-ups/ipn")).isFalse();
        assertThat(ipn.at("/responses/200/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/VnpayTopUpIpnResponse");
        var response = document.at("/components/schemas/VnpayTopUpIpnResponse");
        assertThat(response.path("required")).extracting(JsonNode::asText).containsExactlyInAnyOrder("RspCode", "Message");
        assertThat(response.at("/properties/RspCode/enum")).extracting(JsonNode::asText).containsExactlyInAnyOrder("00", "01", "02", "04", "97", "99");
        assertThat(response.path("properties").has("success")).isFalse();
        var purchase = document.at("/paths/~1api~1v1~1users~1me~1membership~1purchases/post");
        var order = document.at("/paths/~1api~1v1~1users~1me~1membership~1purchases~1{purchaseId}/get");
        assertThat(purchase.at("/parameters/0/name").asText()).isEqualTo("Idempotency-Key");
        assertThat(purchase.at("/security/0/UserAccessToken").isArray()).isTrue();
        assertThat(order.at("/security/0/UserAccessToken").isArray()).isTrue();
        assertThat(document.at("/components/schemas/MembershipPurchase/required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("purchaseId", "packageId", "price", "durationDays", "status", "payment", "appliedAt");
    }

    @Test
    void publishesHoldRequestAndResponses() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        var document = mapper.readTree(response.body());
        var operation = document.at("/paths/~1api~1v1~1internal~1wallet~1hold/post");
        assertThat(operation.path("operationId").asText()).isEqualTo("holdBorrowDeposit");
        assertThat(operation.path("security").get(0).has("InternalApiKey")).isTrue();
        assertThat(operation.path("description").asText()).contains("Internal API Key của Borrow");
        var request = document.at(operation.at("/requestBody/content/application~1json/schema/$ref").asText().substring(1));
        assertThat(request.path("required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("userId", "borrowReference", "operationKey", "amount");
        assertThat(request.path("additionalProperties").asBoolean()).isFalse();
        assertThat(request.at("/properties/amount/type").asText()).isEqualTo("string");
        var schemas = document.at("/components/schemas");
        assertThat(schemas.at("/WalletHoldResponse/properties/messageCode/enum/0").asText())
                .isEqualTo("WALLET_HOLD_SUCCESS");
        assertThat(schemas.at("/WalletHoldNotFoundResponse/allOf/1/properties/messageCode/enum/0").asText())
                .isEqualTo("WALLET_NOT_FOUND");
        assertThat(schemas.at("/WalletHoldConflictResponse/allOf/1/properties/messageCode/enum"))
                .extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("INSUFFICIENT_WALLET_BALANCE", "IDEMPOTENCY_CONFLICT", "DEPOSIT_HOLD_ALREADY_EXISTS", "STATUS_CONFLICT");
    }

    @Test
    void publishesReleaseRequestAndResponses() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        var document = mapper.readTree(response.body());
        var operation = document.at("/paths/~1api~1v1~1internal~1wallet~1release/post");
        assertThat(operation.path("operationId").asText()).isEqualTo("releaseBorrowDeposit");
        assertThat(operation.path("security").get(0).has("InternalApiKey")).isTrue();
        assertThat(operation.path("description").asText()).contains("Internal API Key của Borrow");
        var request = document.at(operation.at("/requestBody/content/application~1json/schema/$ref").asText().substring(1));
        assertThat(request.path("required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("userId", "borrowReference", "operationKey");
        assertThat(request.path("additionalProperties").asBoolean()).isFalse();
        assertThat(request.path("properties").has("amount")).isFalse();
        var responses = operation.path("responses");
        assertThat(responses.at("/200/content/application~1json/example/data/availableDelta").asText()).isEqualTo("50000");
        assertThat(responses.at("/200/content/application~1json/example/data/heldDelta").asText()).isEqualTo("-50000");
        var schemas = document.at("/components/schemas");
        assertThat(schemas.at("/WalletReleaseResponse/properties/messageCode/enum/0").asText())
                .isEqualTo("WALLET_RELEASE_SUCCESS");
        assertThat(schemas.at("/WalletReleaseNotFoundResponse/allOf/1/properties/messageCode/enum"))
                .extracting(JsonNode::asText).containsExactlyInAnyOrder("WALLET_NOT_FOUND", "DEPOSIT_HOLD_NOT_FOUND");
        assertThat(schemas.at("/WalletReleaseConflictResponse/allOf/1/properties/messageCode/enum"))
                .extracting(JsonNode::asText).containsExactlyInAnyOrder("IDEMPOTENCY_CONFLICT", "DEPOSIT_HOLD_ALREADY_CLOSED");
    }

    @Test
    void publishesDeductRequestAndResponses() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        var document = mapper.readTree(response.body());
        var operation = document.at("/paths/~1api~1v1~1internal~1wallet~1deduct/post");
        assertThat(operation.path("operationId").asText()).isEqualTo("deductBorrowDeposit", "getAdminUserWallet", "updateAdminUserMembership");
        assertThat(operation.path("security").get(0).has("InternalApiKey")).isTrue();
        var request = document.at(operation.at("/requestBody/content/application~1json/schema/$ref").asText().substring(1));
        assertThat(request.path("required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("userId", "borrowReference", "operationKey", "amount");
        var responses = operation.path("responses");
        assertThat(responses.at("/200/content/application~1json/example/data/availableDelta").textValue()).isEqualTo("0");
        assertThat(responses.at("/200/content/application~1json/example/data/heldDelta").textValue()).isEqualTo("-20000");
        assertThat(responses.at("/409/content/application~1json/schema/oneOf").size()).isEqualTo(2);
        var example = responses.at("/409/content/application~1json/examples/insufficientHeldAmount/value");
        assertThat(example.path("messageCode").asText()).isEqualTo("INSUFFICIENT_HELD_AMOUNT");
        assertThat(example.at("/data/remainingAmount").textValue()).isEqualTo("15000");
        var exceeded = document.at("/components/schemas/WalletDeductInsufficientAmountResponse/properties/data");
        assertThat(exceeded.path("required")).extracting(JsonNode::asText).containsExactly("remainingAmount");
    }

    @Test
    void publishesWalletTransactionPaginationAndResponseSchemas() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        var document = mapper.readTree(response.body());
        var operation = document.path("paths").path("/api/v1/users/me/wallet/transactions").path("get");
        assertThat(operation.path("security").get(0).has("UserAccessToken")).isTrue();
        assertThat(operation.has("requestBody")).isFalse();
        assertThat(operation.path("parameters")).extracting(parameter -> parameter.path("name").asText())
                .containsExactly("page", "size");
        assertThat(operation.at("/parameters/0/schema/default").asInt(-1)).isZero();
        assertThat(operation.at("/parameters/1/schema/default").asInt()).isEqualTo(20);
        assertThat(operation.at("/parameters/1/schema/maximum").asInt()).isEqualTo(100);
        assertThat(operation.at("/responses/200/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/WalletTransactionListResponse");
        assertThat(operation.path("responses").has("403")).isTrue();
        var schemas = document.path("components").path("schemas");
        assertThat(schemas.path("WalletTransactionListResponse").at("/properties/messageCode/enum/0").asText())
                .isEqualTo("WALLET_TRANSACTION_LIST_SUCCESS");
        assertThat(schemas.path("WalletTransactionPage").path("required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("items", "page", "size", "totalElements");
        assertThat(schemas.path("WalletTransactionItem").path("required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("id", "type", "availableDelta", "heldDelta", "createdAt");
        assertThat(schemas.path("WalletDelta").path("type").asText()).isEqualTo("string");
    }

    @Test
    void publishesWalletFieldsOnlyInTheGetProfileSuccessSchema() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        var schemas = mapper.readTree(response.body()).path("components").path("schemas");
        var extension = schemas.path("UserProfileWithWallet").path("allOf");
        String baseProfile = "#/components/schemas/UserProfile";
        assertThat(extension.get(0).path("$ref").asText()).isEqualTo(baseProfile);
        assertThat(extension.get(1).path("required").toString()).isEqualTo("[\"membershipTier\",\"vipExpiredAt\",\"wallet\"]");
        var properties = extension.get(1).path("properties");
        assertThat(properties.path("vipExpiredAt").path("format").asText()).isEqualTo("date-time");
        assertThat(properties.path("vipExpiredAt").path("nullable").asBoolean()).isTrue();
        assertThat(properties.path("wallet").path("nullable").asBoolean()).isTrue();
        assertThat(properties.path("wallet").path("required").toString()).isEqualTo("[\"availableBalance\",\"heldBalance\"]");
        assertThat(schemas.path("WalletBalance").path("type").asText()).isEqualTo("string");
        assertThat(schemas.path("GetMyProfileResponse").at("/properties/data/$ref").asText())
                .isEqualTo("#/components/schemas/UserProfileWithWallet");
        assertThat(schemas.path("UpdateMyProfileResponse").at("/properties/data/$ref").asText()).isEqualTo(baseProfile);
        assertThat(schemas.path("RegisterLocalUserResponse").at("/properties/data/$ref").asText()).isEqualTo(baseProfile);
        assertThat(schemas.path("CompleteGoogleRegistrationResponse").at("/properties/data/$ref").asText())
                .isEqualTo("#/components/schemas/GoogleRegistrationResult");
        assertThat(schemas.path("GoogleRegistrationResult").at("/properties/user/$ref").asText()).isEqualTo(baseProfile);
        assertThat(schemas.path("UserProfile").path("properties").size()).isEqualTo(9);
    }

    @Test
    void publishesRequiredMembershipFieldsInTheInternalUserSuccessSchema() throws Exception {
        var response = get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        var document = mapper.readTree(response.body());
        var success = document.path("paths").path("/api/v1/internal/users/{id}").path("get")
                .path("responses").path("200").path("content").path("application/json");
        assertThat(success.at("/schema/$ref").asText()).isEqualTo("#/components/schemas/GetInternalUserResponse");
        var schemas = document.path("components").path("schemas");
        assertThat(schemas.path("GetInternalUserResponse").at("/properties/data/$ref").asText())
                .isEqualTo("#/components/schemas/InternalUserSummary");
        for (String type : java.util.List.of("InternalUserSummary", "UserStatusRequest", "UserStatusResult"))
            assertThat(schemas.path(type).at("/properties/status/enum")).extracting(JsonNode::asText)
                    .containsExactly("ACTIVE", "BANNED", "DELETED");
        var conflict = document.path("paths").path("/api/v1/internal/users/{id}/status").at("/patch/responses/409");
        assertThat(conflict.at("/content/application~1json/schema/allOf/1/properties/messageCode/enum"))
                .extracting(JsonNode::asText).contains("STATUS_CONFLICT", "ACCOUNT_HAS_PENDING_PAYMENT", "ACCOUNT_HAS_ACTIVE_VIP");
        var summary = schemas.path("InternalUserSummary");
        assertThat(summary.path("required")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("id", "userName", "fullName", "status", "roles", "membershipTier", "vipExpiredAt");
        assertThat(summary.at("/properties/membershipTier/enum").toString()).isEqualTo("[\"FREE\",\"VIP\"]");
        assertThat(summary.at("/properties/vipExpiredAt/format").asText()).isEqualTo("date-time");
        assertThat(summary.at("/properties/vipExpiredAt/nullable").asBoolean()).isTrue();
        var example = success.at("/examples/USER_GET_SUCCESS/value/data");
        assertThat(example.path("membershipTier").asText()).isEqualTo("FREE");
        assertThat(example.path("vipExpiredAt").isNull()).isTrue();
    }

    @Test
    void servesSwaggerUiWithExecutionAndExternalValidationDisabled() throws Exception {
        assertThat(get("/swagger-ui.html").statusCode()).isEqualTo(302);
        var ui = get("/swagger-ui/index.html");
        assertThat(ui.statusCode()).isEqualTo(200);
        assertThat(ui.body()).contains("swagger-ui-bundle.js");
        assertThat(get("/swagger-ui/swagger-ui-bundle.js").statusCode()).isEqualTo(200);
        var result = get("/v3/api-docs/swagger-config");
        assertThat(result.statusCode()).isEqualTo(200);
        var config = mapper.readTree(result.body());
        assertThat(config.path("url").asText()).isEqualTo("/v3/api-docs");
        assertThat(config.has("supportedSubmitMethods")).isTrue();
        assertThat(config.path("supportedSubmitMethods").isEmpty()).isTrue();
        assertThat(config.path("validatorUrl").asText()).isEmpty();
        assertThat(config.path("persistAuthorization").asBoolean()).isFalse();
    }

    @Test
    void documentationContextDoesNotLoadDatabaseOrEnvironmentFile() {
        assertThat(context.getBeanNamesForType(javax.sql.DataSource.class)).isEmpty();
        assertThat(context.getBeanNamesForType(org.flywaydb.core.Flyway.class)).isEmpty();
        assertThat(context.getEnvironment().getProperty("spring.config.import")).isEmpty();
    }

    @Test
    void documentationAllowlistKeepsOtherPathsProtected() throws Exception {
        assertThat(get("/api/v1/internal/users/3").statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/users/me").statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Accept", path.endsWith(".yaml") ? "*/*" : "application/json")
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
