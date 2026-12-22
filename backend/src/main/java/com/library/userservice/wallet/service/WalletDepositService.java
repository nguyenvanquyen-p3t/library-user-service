package com.library.userservice.wallet.service;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.common.exception.InsufficientHeldAmountException;
import com.library.userservice.wallet.dto.DepositAmountRequest;
import com.library.userservice.wallet.dto.DepositHoldResult;
import com.library.userservice.wallet.dto.ReleaseDepositRequest;
import com.library.userservice.wallet.persistence.WalletDepositRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletDepositService {
    private final WalletDepositRepository deposits;

    public WalletDepositService(WalletDepositRepository deposits) { this.deposits = deposits; }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DepositHoldResult hold(DepositAmountRequest request) {
        int userId = request.userId();
        long amount = Long.parseLong(request.amount());
        deposits.lockOperation(request.operationKey());
        var existing = deposits.findOperation(request.operationKey());
        if (existing.isPresent()) {
            var operation = existing.get();
            if (!"HOLD".equals(operation.type()) || operation.userId() != userId
                    || !request.borrowReference().equals(operation.borrowReference()) || operation.heldDelta() != amount) {
                throw new ApplicationException(ErrorCode.IDEMPOTENCY_CONFLICT);
            }
            return result(operation.id(), operation.availableDelta(), operation.heldDelta());
        }

        // Giữ cùng thứ tự user → ví với xóa mềm. Replay ở trên không tạo cọc mới.
        if (deposits.lockDeletedStatus(userId)) throw new ApplicationException(ErrorCode.STATUS_CONFLICT);
        long available = deposits.lockWallet(userId)
                .orElseThrow(() -> new ApplicationException(ErrorCode.WALLET_NOT_FOUND));
        long depositHoldId = deposits.createHold(userId, request.borrowReference(), amount)
                .orElseThrow(() -> new ApplicationException(ErrorCode.DEPOSIT_HOLD_ALREADY_EXISTS));
        if (available < amount) throw new ApplicationException(ErrorCode.INSUFFICIENT_WALLET_BALANCE);

        deposits.moveBalanceToHold(userId, amount);
        long transactionId = deposits.recordHold(userId, depositHoldId, amount, request.operationKey());
        return result(transactionId, -amount, amount);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DepositHoldResult release(ReleaseDepositRequest request) {
        int userId = request.userId();
        deposits.lockOperation(request.operationKey());
        var existing = deposits.findOperation(request.operationKey());
        if (existing.isPresent()) {
            var operation = existing.get();
            if (!"RELEASE".equals(operation.type()) || operation.userId() != userId
                    || !request.borrowReference().equals(operation.borrowReference())) {
                throw new ApplicationException(ErrorCode.IDEMPOTENCY_CONFLICT);
            }
            return result(operation.id(), operation.availableDelta(), operation.heldDelta());
        }

        deposits.lockWallet(userId).orElseThrow(() -> new ApplicationException(ErrorCode.WALLET_NOT_FOUND));
        var hold = deposits.lockHold(userId, request.borrowReference())
                .orElseThrow(() -> new ApplicationException(ErrorCode.DEPOSIT_HOLD_NOT_FOUND));
        long amount = hold.remainingAmount();
        if (amount == 0) throw new ApplicationException(ErrorCode.DEPOSIT_HOLD_ALREADY_CLOSED);

        deposits.moveBalanceToAvailable(userId, amount);
        deposits.closeHold(hold.id());
        long transactionId = deposits.recordRelease(userId, hold.id(), amount, request.operationKey());
        return result(transactionId, amount, -amount);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DepositHoldResult deduct(DepositAmountRequest request) {
        int userId = request.userId();
        long amount = Long.parseLong(request.amount());
        deposits.lockOperation(request.operationKey());
        var existing = deposits.findOperation(request.operationKey());
        if (existing.isPresent()) {
            var operation = existing.get();
            if (!"DEDUCT".equals(operation.type()) || operation.userId() != userId
                    || !request.borrowReference().equals(operation.borrowReference()) || operation.heldDelta() != -amount) {
                throw new ApplicationException(ErrorCode.IDEMPOTENCY_CONFLICT);
            }
            return result(operation.id(), operation.availableDelta(), operation.heldDelta());
        }

        deposits.lockWallet(userId).orElseThrow(() -> new ApplicationException(ErrorCode.WALLET_NOT_FOUND));
        var hold = deposits.lockHold(userId, request.borrowReference())
                .orElseThrow(() -> new ApplicationException(ErrorCode.DEPOSIT_HOLD_NOT_FOUND));
        long remainingAmount = hold.remainingAmount();
        if (remainingAmount == 0) throw new ApplicationException(ErrorCode.DEPOSIT_HOLD_ALREADY_CLOSED);
        if (amount > remainingAmount) throw new InsufficientHeldAmountException(remainingAmount);

        deposits.deductHeldBalance(userId, amount);
        long newRemainingAmount = remainingAmount - amount;
        if (newRemainingAmount == 0) deposits.closeHold(hold.id());
        else deposits.updateRemainingAmount(hold.id(), newRemainingAmount);
        long transactionId = deposits.recordDeduction(userId, hold.id(), amount, request.operationKey());
        return result(transactionId, 0, -amount);
    }

    private DepositHoldResult result(long transactionId, long availableDelta, long heldDelta) {
        return new DepositHoldResult(transactionId, Long.toString(availableDelta), Long.toString(heldDelta));
    }
}
