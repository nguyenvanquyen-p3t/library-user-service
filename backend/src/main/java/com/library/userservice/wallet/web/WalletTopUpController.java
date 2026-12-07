package com.library.userservice.wallet.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.FieldViolation;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.common.validation.ValidationCode;
import com.library.userservice.security.UserPrincipal;
import com.library.userservice.wallet.dto.WalletTopUpRequest;
import com.library.userservice.wallet.dto.WalletTopUpResult;
import com.library.userservice.wallet.service.WalletTopUpService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
public class WalletTopUpController {
    public static final String PATH = "/api/v1/users/me/wallet/top-ups";
    private final WalletTopUpService service;
    public WalletTopUpController(WalletTopUpService service) { this.service = service; }

    @PostMapping(value = PATH, consumes = "application/json", produces = "application/json")
    public ResponseEntity<ApiResponse<WalletTopUpResult>> create(@AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody WalletTopUpRequest body, HttpServletRequest request) {
        var values = Collections.list(request.getHeaders("Idempotency-Key"));
        if (values.isEmpty()) throw invalid(ValidationCode.REQUIRED);
        if (values.size() != 1 || !values.getFirst().matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw invalid(ValidationCode.INVALID_FORMAT);
        var result = service.create(principal, Long.parseLong(body.amount()), UUID.fromString(values.getFirst()), request.getRemoteAddr());
        return ResponseEntity.status(result.created() ? 201 : 200).header("Cache-Control", "no-store")
                .body(ApiResponse.success(SuccessCode.WALLET_TOP_UP_CREATE_SUCCESS, result.data()));
    }

    @GetMapping(value = PATH + "/{topUpId}", produces = "application/json")
    public ApiResponse<WalletTopUpResult.Read> get(@AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String topUpId) {
        if (!topUpId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new RequestValidationException(List.of(new FieldViolation("topUpId", ValidationCode.INVALID_FORMAT)));
        return ApiResponse.success(SuccessCode.WALLET_TOP_UP_GET_SUCCESS, service.get(principal, UUID.fromString(topUpId)));
    }

    private static RequestValidationException invalid(ValidationCode code) {
        return new RequestValidationException(List.of(new FieldViolation("Idempotency-Key", code)));
    }
}
