package com.library.userservice.wallet.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.security.UserPrincipal;
import com.library.userservice.wallet.dto.WalletTransactionPage;
import com.library.userservice.wallet.service.WalletTransactionService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Hidden // YAML tiếp tục là nguồn hợp đồng OpenAPI.
public class WalletTransactionController {
    private final WalletTransactionService transactions;

    public WalletTransactionController(WalletTransactionService transactions) {
        this.transactions = transactions;
    }

    @GetMapping(value = "/api/v1/users/me/wallet/transactions", produces = "application/json")
    public ApiResponse<WalletTransactionPage> list(@AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "OUT_OF_RANGE") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "OUT_OF_RANGE")
            @Max(value = 100, message = "OUT_OF_RANGE") int size) {
        return ApiResponse.success(SuccessCode.WALLET_TRANSACTION_LIST_SUCCESS, transactions.list(principal, page, size));
    }
}
