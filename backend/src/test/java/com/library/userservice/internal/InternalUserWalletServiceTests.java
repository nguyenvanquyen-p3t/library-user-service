package com.library.userservice.internal;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.internal.dto.InternalUserWalletBalances;
import com.library.userservice.internal.service.InternalUserWalletService;
import com.library.userservice.user.persistence.ProfileWalletRepository;
import com.library.userservice.user.persistence.ProfileWalletRepository.ProfileWallet;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class InternalUserWalletServiceTests {
    private final ProfileWalletRepository wallets = mock(ProfileWalletRepository.class);
    private final InternalUserWalletService service = new InternalUserWalletService(wallets);

    @Test void preservesZeroAndBigintBalancesAsDecimalStrings() {
        when(wallets.findByUserId(3)).thenReturn(Optional.of(new ProfileWallet("FREE", null, 0L, 0L)));
        assertThat(service.getWallet(3)).isEqualTo(new InternalUserWalletBalances("0", "0"));
        when(wallets.findByUserId(3)).thenReturn(Optional.of(new ProfileWallet("VIP", null, Long.MAX_VALUE, 9007199254740993L)));
        assertThat(service.getWallet(3)).isEqualTo(new InternalUserWalletBalances("9223372036854775807", "9007199254740993"));
    }

    @Test void distinguishesMissingUserFromExistingUserWithoutWallet() {
        when(wallets.findByUserId(3)).thenReturn(Optional.empty());
        assertCode(ErrorCode.USER_NOT_FOUND);
        when(wallets.findByUserId(3)).thenReturn(Optional.of(new ProfileWallet("FREE", null, null, null)));
        assertCode(ErrorCode.WALLET_NOT_FOUND);
    }

    @Test void propagatesInfrastructureFailureInsteadOfReportingMissingWallet() {
        var failure = new DataAccessResourceFailureException("private-fixture");
        when(wallets.findByUserId(3)).thenThrow(failure);
        assertThatThrownBy(() -> service.getWallet(3)).isSameAs(failure);
    }

    private void assertCode(ErrorCode code) {
        assertThatThrownBy(() -> service.getWallet(3)).isInstanceOfSatisfying(ApplicationException.class,
                exception -> assertThat(exception.code()).isEqualTo(code));
    }
}
