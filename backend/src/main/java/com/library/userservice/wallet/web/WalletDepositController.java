package com.library.userservice.wallet.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.wallet.dto.DepositHoldResult;
import com.library.userservice.wallet.dto.HoldDepositRequest;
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
    private final WalletDepositService deposits;

    public WalletDepositController(WalletDepositService deposits) { this.deposits = deposits; }

    @PostMapping(value = HOLD_PATH, consumes = "application/json", produces = "application/json")
    public ApiResponse<DepositHoldResult> hold(@Valid @RequestBody HoldDepositRequest request) {
        return ApiResponse.success(SuccessCode.WALLET_HOLD_SUCCESS, deposits.hold(request));
    }
}
