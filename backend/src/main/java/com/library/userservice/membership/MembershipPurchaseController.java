package com.library.userservice.membership;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.common.validation.PaymentRequestIds;
import com.library.userservice.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
public class MembershipPurchaseController {
    public static final String PATH = "/api/v1/users/me/membership/purchases";
    private final MembershipPurchaseService service;

    public MembershipPurchaseController(MembershipPurchaseService service) {
        this.service = service;
    }

    @PostMapping(value = PATH, consumes = "application/json", produces = "application/json")
    public ResponseEntity<ApiResponse<MembershipPurchaseResult>> create(@AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PurchaseRequest body, HttpServletRequest request) {
        var result = service.create(principal, body.packageId(), PaymentRequestIds.idempotencyKey(request), request.getRemoteAddr());
        return ResponseEntity.status(result.created() ? 201 : 200)
                .body(ApiResponse.success(SuccessCode.MEMBERSHIP_PURCHASE_CREATE_SUCCESS, result.data()));
    }

    @GetMapping(value = PATH + "/{purchaseId}", produces = "application/json")
    public ApiResponse<MembershipPurchaseResult> get(@AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String purchaseId) {
        var result = service.get(principal.userId(), PaymentRequestIds.parse("purchaseId", purchaseId));
        return ApiResponse.success(SuccessCode.MEMBERSHIP_PURCHASE_GET_SUCCESS, result);
    }

    public record PurchaseRequest(@NotBlank(message = "REQUIRED")
            @Pattern(regexp = "[^\\x00]*", message = "INVALID_FORMAT") String packageId) {}
}
