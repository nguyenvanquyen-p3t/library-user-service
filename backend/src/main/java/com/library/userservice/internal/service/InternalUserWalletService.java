package com.library.userservice.internal.service;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.internal.dto.InternalUserWalletBalances;
import com.library.userservice.user.persistence.ProfileWalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InternalUserWalletService {
    private final ProfileWalletRepository wallets;

    public InternalUserWalletService(ProfileWalletRepository wallets) { this.wallets = wallets; }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public InternalUserWalletBalances getWallet(int id) {
        var wallet = wallets.findByUserId(id).orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND));
        if (wallet.availableBalance() == null) throw new ApplicationException(ErrorCode.WALLET_NOT_FOUND);
        return new InternalUserWalletBalances(Long.toString(wallet.availableBalance()), Long.toString(wallet.heldBalance()));
    }
}
