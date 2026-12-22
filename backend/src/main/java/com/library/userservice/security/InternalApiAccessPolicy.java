package com.library.userservice.security;

import static com.library.userservice.security.InternalService.*;

import com.library.userservice.internal.web.InternalStatisticsController;
import com.library.userservice.internal.web.InternalUserController;
import com.library.userservice.internal.web.InternalUserListController;
import com.library.userservice.internal.web.InternalUserMembershipController;
import com.library.userservice.internal.web.InternalUserStatusController;
import com.library.userservice.internal.web.InternalUserWalletController;
import com.library.userservice.internal.web.IntrospectionController;
import com.library.userservice.wallet.web.WalletDepositController;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Set;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

final class InternalApiAccessPolicy {
    private InternalApiAccessPolicy() {}

    record Rule(String method, RequestMatcher path, Set<InternalService> callers) {
        Rule(String method, String path, InternalService... callers) {
            this(method, PathPatternRequestMatcher.withDefaults().matcher(path), Set.of(callers));
        }

        boolean permits(InternalService caller) {
            return callers.contains(caller);
        }
    }

    static final Rule INTROSPECTION = new Rule("POST", IntrospectionController.PATH, GATEWAY, BORROW, BOOK, ADMIN);
    private static final List<Rule> RULES = List.of(
            INTROSPECTION,
            new Rule("GET", InternalUserController.PATH, BORROW, BOOK, ADMIN),
            new Rule("GET", InternalUserWalletController.PATH, BORROW, ADMIN),
            new Rule("POST", WalletDepositController.HOLD_PATH, BORROW),
            new Rule("POST", WalletDepositController.RELEASE_PATH, BORROW),
            new Rule("POST", WalletDepositController.DEDUCT_PATH, BORROW),
            new Rule("GET", InternalUserListController.PATH, ADMIN),
            new Rule("GET", InternalStatisticsController.USERS_PATH, ADMIN),
            new Rule("GET", InternalStatisticsController.REVENUE_PATH, ADMIN),
            new Rule("PATCH", InternalUserStatusController.PATH, ADMIN),
            new Rule("PATCH", InternalUserMembershipController.PATH, ADMIN));

    static Rule match(HttpServletRequest request) {
        for (var rule : RULES) if (rule.path().matches(request)) return rule;
        return null;
    }
}
