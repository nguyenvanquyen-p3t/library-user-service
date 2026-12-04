package com.library.userservice.wallet.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.wallet.dto.DepositAmountRequest;
import com.library.userservice.wallet.dto.DepositHoldResult;
import com.library.userservice.wallet.dto.ReleaseDepositRequest;
import com.library.userservice.wallet.service.WalletDepositService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Hidden // YAML tiếp tục là nguồn hợp đồng OpenAPI.
public class WalletDepositController {
    public static final String HOLD_PATH = "/api/v1/internal/wallet/hold";
    public static final String RELEASE_PATH = "/api/v1/internal/wallet/release";
    public static final String DEDUCT_PATH = "/api/v1/internal/wallet/deduct";
    private final WalletDepositService deposits;

    public WalletDepositController(WalletDepositService deposits) { this.deposits = deposits; }

    @PostMapping(value = HOLD_PATH, consumes = "application/json", produces = "application/json")
    public ApiResponse<DepositHoldResult> hold(@Valid @RequestBody DepositAmountRequest request) {
        return ApiResponse.success(SuccessCode.WALLET_HOLD_SUCCESS, deposits.hold(request));
    }

    @PostMapping(value = RELEASE_PATH, consumes = "application/json", produces = "application/json")
    public ApiResponse<DepositHoldResult> release(@Valid @RequestBody ReleaseDepositRequest request) {
        return ApiResponse.success(SuccessCode.WALLET_RELEASE_SUCCESS, deposits.release(request));
    }

    @PostMapping(value = DEDUCT_PATH, consumes = "application/json", produces = "application/json")
    public ApiResponse<DepositHoldResult> deduct(@Valid @RequestBody DepositAmountRequest request) {
        return ApiResponse.success(SuccessCode.WALLET_DEDUCT_SUCCESS, deposits.deduct(request));
    }
}
