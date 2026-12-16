package com.library.userservice.internal.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.internal.dto.MembershipRevenueStatistics;
import com.library.userservice.internal.dto.UserStatistics;
import com.library.userservice.internal.service.InternalStatisticsService;
import com.library.userservice.internal.service.StatisticsPeriod;
import io.swagger.v3.oas.annotations.Hidden;
import java.time.Clock;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Hidden
public class InternalStatisticsController {
    public static final String USERS_PATH = "/api/v1/internal/stats/users";
    public static final String REVENUE_PATH = "/api/v1/internal/stats/membership-revenue";
    private final InternalStatisticsService statistics;
    private final Clock clock;

    public InternalStatisticsController(InternalStatisticsService statistics, Clock clock) {
        this.statistics = statistics;
        this.clock = clock;
    }

    @GetMapping(value = USERS_PATH, produces = "application/json")
    public ApiResponse<UserStatistics> users(@RequestParam MultiValueMap<String, String> query) {
        return ApiResponse.success(SuccessCode.USER_STATISTICS_SUCCESS,
                statistics.users(StatisticsPeriod.parse(query, clock.instant())));
    }

    @GetMapping(value = REVENUE_PATH, produces = "application/json")
    public ApiResponse<MembershipRevenueStatistics> revenue(@RequestParam MultiValueMap<String, String> query) {
        return ApiResponse.success(SuccessCode.MEMBERSHIP_REVENUE_STATISTICS_SUCCESS,
                statistics.revenue(StatisticsPeriod.parse(query, clock.instant())));
    }
}
