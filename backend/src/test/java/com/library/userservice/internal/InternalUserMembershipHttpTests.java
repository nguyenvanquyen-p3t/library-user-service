package com.library.userservice.internal;

import com.library.userservice.security.InternalService;
import com.library.userservice.common.exception.*;
import com.library.userservice.config.*;
import com.library.userservice.internal.dto.*;
import com.library.userservice.internal.service.InternalUserMembershipService;
import com.library.userservice.internal.web.InternalUserMembershipController;
import com.library.userservice.security.*;
import com.library.userservice.session.persistence.*;
import com.library.userservice.user.persistence.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.dao.DataAccessResourceFailureException;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = InternalUserMembershipHttpTests.Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.config.import=", "debug=false"})
class InternalUserMembershipHttpTests extends UserSecurityTestKeys {
    @Configuration(proxyBeanMethods = false)
    @TestComponent
    @EnableAutoConfiguration(excludeName = {"org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
            "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration", "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration"})
    @Import({ApiSecurityConfiguration.class, UserSecurityConfiguration.class, JsonConfiguration.class, SecurityErrorWriter.class,
            ApiExceptionHandler.class, AdminActorAuthenticator.class, UserSessionAuthenticator.class, InternalUserMembershipController.class})
    static class Application {
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean UserSessionRepository sessions() { return mock(UserSessionRepository.class); }
        @Bean RoleRepository roles() { return mock(RoleRepository.class); }
        @Bean InternalUserMembershipService memberships() { return mock(InternalUserMembershipService.class); }
    }
    @Autowired UserRepository users;
    @Autowired UserSessionRepository sessions;
    @Autowired RoleRepository roles;
    @Autowired InternalUserMembershipService memberships;
    @Autowired UserAccessTokenService jwt;
    @Autowired JsonMapper mapper;
    @LocalServerPort int port;
    final HttpClient client = HttpClient.newHttpClient();
    final UUID sid = UUID.randomUUID();
    static final String PATH = "/api/v1/internal/users/3/membership";
    static final String FREE = "{\"membershipTier\":\"FREE\",\"reason\":\"Hỗ trợ\"}";
    String access;
    User actor;
    UserSession session;

    @BeforeEach void setup() {
        reset(users, sessions, roles, memberships);
        actor = new User(); actor.setStatus(UserStatus.ACTIVE);
        session = new UserSession(); session.setUserId(9); session.setExpiresAt(Instant.now().plusSeconds(3600));
        when(users.findById(9)).thenReturn(Optional.of(actor)); when(sessions.findById(sid)).thenReturn(Optional.of(session));
        when(roles.findNamesByUserId(9)).thenReturn(List.of("ADMIN")); access = jwt.issue(9, sid);
        when(memberships.updateMembership(eq(InternalService.ADMIN), any(), eq(3), any())).thenReturn(new MembershipUpdateResult(3, "FREE", null));
    }

    @Test void adminKeyAndActorWorkAndAuthorizationIsIgnored() throws Exception {
        var response = client.send(builder("PATCH", PATH, FREE, access).header("Authorization", "Basic ignored")
                .header("Authorization", "Bearer duplicate").header("X-User-Id", "999").build(), HttpResponse.BodyHandlers.ofString());
        code(response, 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
        var data = mapper.readTree(response.body()).path("data");
        assertThat(data.size()).isEqualTo(3); assertThat(data.path("vipExpiredAt").isNull()).isTrue();
        verify(memberships).updateMembership(eq(InternalService.ADMIN), argThat(a -> a.userId() == 9 && a.sessionId().equals(sid)), eq(3), any());
        code(send("PATCH", PATH, "{\"membershipTier\":\"FREE\",\"reason\":\"Hỗ trợ\",\"vipExpiredAt\":null}", access), 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
    }

    @Test void missingMalformedAndRepeatedActorTokensCannotBeReplacedByBearerQueryOrCookie() throws Exception {
        code(send("PATCH", PATH, "broken", null), 401, "AUTHENTICATION_REQUIRED");
        for (String token : List.of("", "invalid", "Bearer " + access, access + "x"))
            code(send("PATCH", PATH, FREE, token), 401, "ADMIN_ACTOR_INVALID");
        code(client.send(builder("PATCH", PATH, FREE, access).header("X-Admin-Access-Token", access).build(), HttpResponse.BodyHandlers.ofString()), 401, "ADMIN_ACTOR_INVALID");
        code(client.send(builder("PATCH", PATH + "?accessToken=" + access, FREE, null).header("Cookie", "accessToken=" + access)
                .header("Authorization", "Bearer " + access).build(), HttpResponse.BodyHandlers.ofString()), 401, "AUTHENTICATION_REQUIRED");
        verifyNoInteractions(memberships);
    }

    @Test void currentActorStatusSessionAndRolesHaveExistingErrors() throws Exception {
        when(roles.findNamesByUserId(9)).thenReturn(List.of("READER")); code(send("PATCH", PATH, FREE, access), 403, "ACCESS_DENIED");
        when(roles.findNamesByUserId(9)).thenReturn(List.of("ADMIN")); actor.setStatus(UserStatus.BANNED);
        code(send("PATCH", PATH, FREE, access), 403, "ACCESS_DENIED"); actor.setStatus(UserStatus.ACTIVE);
        session.setExpiresAt(Instant.now().minusSeconds(1)); code(send("PATCH", PATH, FREE, access), 401, "ADMIN_ACTOR_INVALID");
        session.setExpiresAt(Instant.now().plusSeconds(60)); session.setRevokedAt(Instant.now());
        code(send("PATCH", PATH, FREE, access), 401, "ADMIN_ACTOR_INVALID"); verifyNoInteractions(memberships);
    }

    @Test void validatesConditionalFieldsReasonAndStrictJsonTypes() throws Exception {
        violation("{}", "membershipTier", "REQUIRED");
        violation("{\"membershipTier\":null,\"reason\":\"x\"}", "membershipTier", "REQUIRED");
        violation("{\"membershipTier\":\"OTHER\",\"reason\":\"x\"}", "membershipTier", "INVALID_VALUE");
        violation("{\"membershipTier\":1,\"reason\":\"x\"}", "membershipTier", "TYPE_MISMATCH");
        violation("{\"membershipTier\":\"FREE\"}", "reason", "REQUIRED");
        for (String reason : List.of("", "   ", "\u2003"))
            violation(mapper.writeValueAsString(Map.of("membershipTier", "FREE", "reason", reason)), "reason", "NOT_BLANK");
        for (String reason : List.of("x\ny", "\rx", "x\u0000", "x\t", "x\u2028y", "x\u2029y"))
            violation(mapper.writeValueAsString(Map.of("membershipTier", "FREE", "reason", reason)), "reason", "INVALID_FORMAT");
        violation(mapper.writeValueAsString(Map.of("membershipTier", "FREE", "reason", "x".repeat(501))), "reason", "INVALID_LENGTH");
        violation("{\"membershipTier\":\"FREE\",\"reason\":42}", "reason", "TYPE_MISMATCH");
        violation("{\"membershipTier\":\"FREE\",\"reason\":\"x\",\"roles\":[]}", "roles", "UNKNOWN_FIELD");
        violation("{\"membershipTier\":\"VIP\",\"reason\":\"x\"}", "vipExpiredAt", "REQUIRED");
        for (String date : List.of("bad", "2026-12-31T00:00:00", "2026-02-30T00:00:00Z", "0000-12-31T00:00:00Z"))
            violation(mapper.writeValueAsString(Map.of("membershipTier", "VIP", "reason", "x", "vipExpiredAt", date)), "vipExpiredAt", "INVALID_FORMAT");
        violation("{\"membershipTier\":\"VIP\",\"reason\":\"x\",\"vipExpiredAt\":42}", "vipExpiredAt", "TYPE_MISMATCH");
        violation("{\"membershipTier\":\"FREE\",\"reason\":\"x\",\"vipExpiredAt\":\"2026-12-31T00:00:00Z\"}", "vipExpiredAt", "INVALID_VALUE");
        verifyNoInteractions(memberships);
    }

    @Test void acceptsNormalizedReasonAndOffsetDateAndMapsPostLockValidation() throws Exception {
        var body = mapper.writeValueAsString(Map.of("membershipTier", "VIP", "reason", "  " + "x".repeat(500) + "  ", "vipExpiredAt", "2026-12-31T07:00:00.123456789+07:00"));
        code(send("PATCH", PATH, body, access), 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
        when(memberships.updateMembership(eq(InternalService.ADMIN), any(), anyInt(), any())).thenThrow(new RequestValidationException(List.of(
                new com.library.userservice.common.api.FieldViolation("vipExpiredAt", com.library.userservice.common.validation.ValidationCode.OUT_OF_RANGE))));
        violation(body, "vipExpiredAt", "OUT_OF_RANGE");
    }

    @Test void methodMediaTypeBodyIdAndNeighboringPathsStayProtected() throws Exception {
        code(send("PATCH", PATH, "{", access), 400, "INVALID_REQUEST"); code(send("PATCH", PATH, "", access), 400, "INVALID_REQUEST");
        for (String id : List.of("0", "-1", "abc", "2147483648"))
            code(send("PATCH", "/api/v1/internal/users/" + id + "/membership", FREE, access), 400, "VALIDATION_ERROR");
        code(send("POST", PATH, FREE, access), 405, "METHOD_NOT_ALLOWED");
        code(client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + PATH)).header(KEY_HEADER, ADMIN_KEY).header("X-Admin-Access-Token", access)
                .header("Content-Type", "text/plain").method("PATCH", HttpRequest.BodyPublishers.ofString(FREE)).build(), HttpResponse.BodyHandlers.ofString()), 415, "UNSUPPORTED_MEDIA_TYPE");
        code(send("PATCH", PATH + "/extra", FREE, access), 403, "ACCESS_DENIED"); verifyNoInteractions(memberships);
    }

    @Test void mapsInfrastructureAndBusinessErrorsWithoutExposingInputs() throws Exception {
        when(memberships.updateMembership(eq(InternalService.ADMIN), any(), anyInt(), any())).thenThrow(new DataAccessResourceFailureException("private-fixture"));
        code(send("PATCH", PATH, FREE, access), 503, "SERVICE_UNAVAILABLE");
        doThrow(new ApplicationException(com.library.userservice.common.api.ErrorCode.USER_NOT_FOUND)).when(memberships).updateMembership(eq(InternalService.ADMIN), any(), anyInt(), any());
        code(send("PATCH", PATH, FREE, access), 404, "USER_NOT_FOUND");
        doThrow(new IllegalStateException("private-fixture")).when(memberships).updateMembership(eq(InternalService.ADMIN), any(), anyInt(), any());
        code(send("PATCH", PATH, FREE, access), 500, "INTERNAL_ERROR");
    }

    void violation(String body, String field, String validationCode) throws Exception {
        var response = send("PATCH", PATH, body, access); code(response, 400, "VALIDATION_ERROR");
        var errors = mapper.readTree(response.body()).path("data").path("errors");
        boolean found = false;
        for (var error : errors) if (field.equals(error.path("field").asText()) && validationCode.equals(error.path("code").asText())) found = true;
        assertThat(found).as(response.body()).isTrue();
    }
    HttpRequest.Builder builder(String method, String path, String body, String token) {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header(KEY_HEADER, ADMIN_KEY).header("Content-Type", "application/json");
        if (token != null) builder.header("X-Admin-Access-Token", token);
        return builder.method(method, HttpRequest.BodyPublishers.ofString(body));
    }
    HttpResponse<String> send(String method, String path, String body, String token) throws Exception {
        return client.send(builder(method, path, body, token).build(), HttpResponse.BodyHandlers.ofString());
    }
    void code(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(mapper.readTree(response.body()).path("messageCode").asText()).isEqualTo(code);
        if (status == 401) assertThat(response.headers().firstValue("WWW-Authenticate")).contains("Bearer");
        else assertThat(response.headers().firstValue("WWW-Authenticate")).isEmpty();
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty(); assertThat(response.body()).doesNotContain("private-fixture", "PasswordHash", "TokenHash");
    }
}
