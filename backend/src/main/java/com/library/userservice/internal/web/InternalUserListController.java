package com.library.userservice.internal.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.internal.dto.InternalUserPage;
import com.library.userservice.internal.service.InternalUserListService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Hidden // YAML tiếp tục là nguồn hợp đồng OpenAPI.
public class InternalUserListController {
    public static final String PATH = "/api/v1/internal/users";
    private final InternalUserListService users;

    public InternalUserListController(InternalUserListService users) { this.users = users; }

    @GetMapping(value = PATH, produces = "application/json")
    public ApiResponse<InternalUserPage> list(
            @RequestParam(required = false) @Pattern(regexp = "[^\\x00]*", message = "INVALID_FORMAT") String keyword,
            @RequestParam(required = false) @Pattern(regexp = "FREE|VIP", message = "INVALID_VALUE") String membershipTier,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "OUT_OF_RANGE") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "OUT_OF_RANGE")
            @Max(value = 100, message = "OUT_OF_RANGE") int size) {
        return ApiResponse.success(SuccessCode.USER_LIST_SUCCESS, users.list(keyword, membershipTier, page, size));
    }
}
