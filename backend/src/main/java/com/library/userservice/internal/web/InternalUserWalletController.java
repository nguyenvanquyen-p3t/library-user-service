package com.library.userservice.internal.web;

import com.library.userservice.common.api.ApiResponse;
import com.library.userservice.common.api.SuccessCode;
import com.library.userservice.internal.dto.InternalUserWalletBalances;
import com.library.userservice.internal.service.InternalUserWalletService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Hidden // YAML tiếp tục là nguồn hợp đồng OpenAPI.
public class InternalUserWalletController {
    public static final String PATH = "/api/v1/internal/users/{id}/wallet";
    private final InternalUserWalletService wallets;

    public InternalUserWalletController(InternalUserWalletService wallets) { this.wallets = wallets; }

    @GetMapping(value = PATH, produces = "application/json")
    public ApiResponse<InternalUserWalletBalances> get(@PathVariable @Min(value = 1, message = "OUT_OF_RANGE") int id) {
        return ApiResponse.success(SuccessCode.WALLET_GET_SUCCESS, wallets.getWallet(id));
    }
}
