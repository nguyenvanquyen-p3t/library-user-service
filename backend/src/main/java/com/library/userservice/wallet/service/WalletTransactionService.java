package com.library.userservice.wallet.service;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.security.UserPrincipal;
import com.library.userservice.wallet.dto.WalletTransactionPage;
import com.library.userservice.wallet.persistence.WalletTransactionRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletTransactionService {
    private final WalletTransactionRepository transactions;

    public WalletTransactionService(WalletTransactionRepository transactions) {
        this.transactions = transactions;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public WalletTransactionPage list(UserPrincipal principal, int page, int size) {
        int userId = principal.userId();
        if (!transactions.walletExists(userId)) throw new ApplicationException(ErrorCode.ACCESS_DENIED);

        long total = transactions.countByUserId(userId);
        long offset = (long) page * size;
        var items = offset >= total ? List.<WalletTransactionPage.Item>of()
                : transactions.findPageByUserId(userId, size, offset);
        return new WalletTransactionPage(items, page, size, total);
    }
}
