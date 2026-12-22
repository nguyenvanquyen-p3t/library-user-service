package com.library.userservice.config;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.security.InternalApiKeyAuthenticationFilter;
import com.library.userservice.security.InternalApiKeyAuthenticator;
import com.library.userservice.security.InternalApiKeyProperties;
import com.library.userservice.security.SecurityErrorWriter;
import com.library.userservice.security.IntrospectionProtocolFilter;
import com.library.userservice.internal.web.IntrospectionController;
import com.library.userservice.internal.web.InternalStatisticsController;
import com.library.userservice.internal.web.InternalUserController;
import com.library.userservice.internal.web.InternalUserListController;
import com.library.userservice.internal.web.InternalUserStatusController;
import com.library.userservice.internal.web.InternalUserMembershipController;
import com.library.userservice.internal.web.InternalUserWalletController;
import com.library.userservice.auth.web.GoogleAuthController;
import com.library.userservice.auth.web.PasswordResetController;
import com.library.userservice.auth.web.RegistrationController;
import com.library.userservice.security.AdminActorAuthenticationFilter;
import com.library.userservice.security.AdminActorAuthenticator;
import com.library.userservice.security.UserAccessTokenService;
import com.library.userservice.security.UserBearerAuthenticationFilter;
import com.library.userservice.security.UserSessionAuthenticator;
import com.library.userservice.wallet.web.WalletDepositController;
import com.library.userservice.wallet.web.VnpayIpnController;
import com.library.userservice.wallet.web.WalletTopUpController;
import com.library.userservice.membership.MembershipPurchaseController;
import com.library.userservice.security.VnpayIpnProtocolFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties(InternalApiKeyProperties.class)
public class ApiSecurityConfiguration {
    @Bean
    InternalApiKeyAuthenticator internalKeys(InternalApiKeyProperties keys,
            @Value("${app.membership.purchase.admin-base-url:}") String adminUrl) {
        return new InternalApiKeyAuthenticator(keys, adminUrl);
    }

    @Bean
    @Order(1)
    SecurityFilterChain vnpayIpnSecurityFilterChain(HttpSecurity http, JsonMapper mapper) throws Exception {
        return stateless(http).securityMatcher(VnpayIpnController.PATH)
                .headers(headers -> headers.addHeaderWriter((request, response) -> response.setHeader("Cache-Control", "no-store")))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .addFilterBefore(new VnpayIpnProtocolFilter(mapper), AnonymousAuthenticationFilter.class).build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain publicTokenSecurityFilterChain(HttpSecurity http) throws Exception {
        // Khớp mọi method để MVC trả đúng 405/415, kể cả khi client gửi Bearer cũ.
        return stateless(http).securityMatcher("/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout",
                        RegistrationController.REQUEST_CODE_PATH, RegistrationController.REGISTER_PATH,
                        PasswordResetController.REQUEST_CODE_PATH, PasswordResetController.RESET_PATH,
                        GoogleAuthController.GOOGLE_PATH, GoogleAuthController.REGISTER_PATH)
                .headers(headers -> headers.addHeaderWriter((request, response) -> response.setHeader("Cache-Control", "no-store")))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
    }

    @Bean
    @Order(3)
    SecurityFilterChain introspectionSecurityFilterChain(HttpSecurity http, JsonMapper mapper,
            InternalApiKeyAuthenticator keys, SecurityErrorWriter errors) throws Exception {
        return stateless(http).securityMatcher(IntrospectionController.PATH)
                .headers(headers -> headers.addHeaderWriter((request, response) -> response.setHeader("Cache-Control", "no-store")))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .addFilterBefore(new InternalApiKeyAuthenticationFilter(keys, errors), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new IntrospectionProtocolFilter(mapper), InternalApiKeyAuthenticationFilter.class).build();
    }

    @Bean
    @Order(4)
    SecurityFilterChain internalSecurityFilterChain(HttpSecurity http, InternalApiKeyAuthenticator keys,
            SecurityErrorWriter errors) throws Exception {
        return stateless(http).securityMatcher(InternalUserListController.PATH, InternalUserController.PATH,
                        InternalStatisticsController.USERS_PATH, InternalStatisticsController.REVENUE_PATH,
                        InternalUserWalletController.PATH,
                        WalletDepositController.HOLD_PATH, WalletDepositController.RELEASE_PATH,
                        WalletDepositController.DEDUCT_PATH)
                .headers(headers -> headers.addHeaderWriter((request, response) -> response.setHeader("Cache-Control", "no-store")))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .addFilterBefore(new InternalApiKeyAuthenticationFilter(keys, errors), AnonymousAuthenticationFilter.class).build();
    }

    @Bean
    @Order(5)
    SecurityFilterChain internalAdminSecurityFilterChain(HttpSecurity http, InternalApiKeyAuthenticator keys,
            AdminActorAuthenticator actors, SecurityErrorWriter errors) throws Exception {
        return stateless(http).securityMatcher(InternalUserStatusController.PATH, InternalUserMembershipController.PATH)
                .headers(headers -> headers.addHeaderWriter((request, response) -> response.setHeader("Cache-Control", "no-store")))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> errors.write(response, ErrorCode.AUTHENTICATION_REQUIRED))
                        .accessDeniedHandler((request, response, exception) -> errors.write(response, ErrorCode.ACCESS_DENIED)))
                .addFilterBefore(new AdminActorAuthenticationFilter(actors, errors), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new InternalApiKeyAuthenticationFilter(keys, errors), AdminActorAuthenticationFilter.class).build();
    }

    @Bean
    @Order(6)
    SecurityFilterChain otherInternalPaths(HttpSecurity http, InternalApiKeyAuthenticator keys,
            SecurityErrorWriter errors) throws Exception {
        return stateless(http).securityMatcher("/api/v1/internal/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().denyAll())
                .addFilterBefore(new InternalApiKeyAuthenticationFilter(keys, errors), AnonymousAuthenticationFilter.class).build();
    }

    @Bean
    @Order(7)
    SecurityFilterChain userApiSecurityFilterChain(HttpSecurity http, UserAccessTokenService tokens,
            UserSessionAuthenticator sessions, SecurityErrorWriter errors) throws Exception {
        return stateless(http)
                .headers(headers -> headers.addHeaderWriter((request, response) -> {
                    String path = request.getServletPath();
                    if (path.equals(WalletTopUpController.PATH) || path.startsWith(WalletTopUpController.PATH + "/")
                            || path.equals(MembershipPurchaseController.PATH) || path.startsWith(MembershipPurchaseController.PATH + "/"))
                        response.setHeader("Cache-Control", "no-store");
                }))
                .authorizeHttpRequests(auth -> auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> errors.write(response, ErrorCode.AUTHENTICATION_REQUIRED))
                        .accessDeniedHandler((request, response, exception) -> errors.write(response, ErrorCode.ACCESS_DENIED)))
                .addFilterBefore(new UserBearerAuthenticationFilter(tokens, sessions, errors), AnonymousAuthenticationFilter.class)
                .build();
    }

    private HttpSecurity stateless(HttpSecurity http) throws Exception {
        return http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable).logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable);
    }
}
