package com.library.userservice.internal.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.internal.dto.MembershipUpdateRequest;
import com.library.userservice.internal.dto.MembershipUpdateResult;
import com.library.userservice.internal.service.InternalUserMembershipService;
import com.library.userservice.security.AdminActor;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Hidden
public class InternalUserMembershipController {
    public static final String PATH = "/api/v1/internal/users/{id}/membership";
    private final InternalUserMembershipService memberships;
    public InternalUserMembershipController(InternalUserMembershipService memberships) { this.memberships = memberships; }

    @PatchMapping(value = PATH, consumes = "application/json", produces = "application/json")
    public ApiResponse<MembershipUpdateResult> update(@AuthenticationPrincipal AdminActor actor,
            @PathVariable @Min(value = 1, message = "OUT_OF_RANGE") int id, @RequestBody MembershipUpdateRequest request) {
        request.validatedExpiry();
        return ApiResponse.success(SuccessCode.USER_MEMBERSHIP_UPDATE_SUCCESS, memberships.updateMembership(actor, id, request));
    }
}
