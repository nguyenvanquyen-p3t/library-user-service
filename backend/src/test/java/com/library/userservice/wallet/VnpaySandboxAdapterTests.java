package com.library.userservice.wallet;

import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter;
import com.library.userservice.wallet.payment.WalletTopUpProperties;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static com.library.userservice.wallet.VnpayTestSupport.*;
import static org.assertj.core.api.Assertions.*;

class VnpaySandboxAdapterTests {
    static final UUID ID = UUID.fromString("0f4df00c-f2bf-4d5f-9ef5-42203deeb92e");
    static final Instant NOW = Instant.parse("2026-12-07T03:00:00Z");
    final VnpaySandboxAdapter adapter = new VnpaySandboxAdapter(new WalletTopUpProperties("TESTCODE", SECRET, RETURN, 5000, 5000000));

    @Test void matchesIndependentPythonHmacVectorAndFixedSandboxParameters() {
        adapter.validateNewAmount(50000);
        String url = adapter.paymentUrl(VnpaySandboxAdapter.Purpose.WT, ID, 50000, NOW, NOW.plusSeconds(900), "127.0.0.1");
        // Vector tính độc lập bằng Python hmac/hashlib + urllib.parse.urlencode.
        assertThat(url).startsWith(VnpaySandboxAdapter.PAYMENT_URL + "?")
                .endsWith("vnp_SecureHash=ceb1adced71b1a5e6a5c319597878026087db10647844f7a502e2ae9867e1609699cab6f46f42b94897ed460db00e83c2006748db9a83e37a3ca1e56a5d1c565")
                .contains("vnp_Amount=5000000", "vnp_BankCode=VNBANK", "vnp_CreateDate=20261207100000", "vnp_ExpireDate=20261207101500",
                        "vnp_OrderInfo=Nap+vi+0f4df00cf2bf4d5f9ef542203deeb92e", "b%3Dtwo%2Bwords")
                .doesNotContain("SecureHashType", SECRET);
    }

    @Test void verifiesAllFieldsAndPreservesEncodedPlusPercentUnicodeAndEmptyExtensions() {
        var fields = fields(ID, NOW, "000123", 50000);
        fields.put("vnp_Extension", "a + b% / ☃"); fields.put("vnp_Empty", "");
        String query = signed(fields);
        var verified = adapter.verify(query, NOW);
        assertThat(verified.transaction()).isEqualTo("000123"); assertThat(verified.amount()).isEqualTo(50000);
        assertThat(verified.paidAt()).isEqualTo(NOW); assertThat(verified.outcome()).isEqualTo("SUCCEEDED");
        assertRejected(query.replace("vnp_Extension=", "vnp_Extension=x"), "97");
        assertThat(adapter.verify(query + "&vnp_SecureHashType=SHA256", NOW).outcome()).isEqualTo("SUCCEEDED");
    }

    @Test void rejectsDuplicateDecodedNamesMalformedEncodingAndBadSignatures() {
        String query = signed(fields(ID, NOW, "123", 50000));
        for (String suffix : new String[]{"&vnp_Amount=5000000", "&%76np_Amount=5000000", "&extra=%FF", "&extra=%GG", "&extra=%"})
            assertRejected(query + suffix, "99");
        assertRejected(null, "97"); assertRejected(query.replaceFirst("vnp_SecureHash=.", "vnp_SecureHash=x"), "97");
        assertRejected(query.replace("5000000", "5100000"), "97");
    }

    @ParameterizedTest
    @CsvSource({"00,00,SUCCEEDED", "24,02,CANCELLED", "11,02,EXPIRED", "09,02,FAILED", "10,02,FAILED", "12,02,FAILED",
            "13,02,FAILED", "51,02,FAILED", "65,02,FAILED", "75,02,FAILED", "79,02,FAILED", "99,02,FAILED"})
    void mapsConfirmedResultPairs(String response, String status, String expected) {
        var fields = fields(ID, NOW, "123", 50000);
        fields.put("vnp_ResponseCode", response); fields.put("vnp_TransactionStatus", status);
        assertThat(adapter.verify(signed(fields), NOW).outcome()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"00,02", "24,00", "07,00", "00,07", "99,01", "00,04", "00,05", "00,06", "00,09", "88,02"})
    void leavesUnknownIncompleteAndConflictingResultsUnresolved(String response, String status) {
        var fields = fields(ID, NOW, "123", 50000);
        fields.put("vnp_ResponseCode", response); fields.put("vnp_TransactionStatus", status);
        assertThat(adapter.verify(signed(fields), NOW).outcome()).isNull();
    }

    @Test void requiresSignedEvidenceAndExactIntegerAmountWithoutRequiringCallbackCurrency() {
        for (String name : new String[]{"vnp_TransactionNo", "vnp_PayDate", "vnp_OrderInfo", "vnp_BankCode"}) {
            var fields = fields(ID, NOW, "123", 50000); fields.remove(name); assertRejected(signed(fields), "99");
        }
        var fields = fields(ID, NOW, "0", 50000); assertRejected(signed(fields), "99");
        fields.put("vnp_TransactionNo", "123"); fields.put("vnp_PayDate", "20260230000000"); assertRejected(signed(fields), "99");
        assertRejected(signed(fields(ID, NOW.plusSeconds(1), "123", 50000)), "99");
        fields = fields(ID, NOW, "123", 50000); fields.put("vnp_Amount", "5000001"); assertRejected(signed(fields), "04");
        fields.put("vnp_Amount", "5000000"); fields.put("vnp_TmnCode", "OTHERCOD"); assertRejected(signed(fields), "99");
        fields.put("vnp_TmnCode", "TESTCODE"); fields.put("vnp_TxnRef", "VIP123"); assertRejected(signed(fields), "01");
    }

    @Test void missingConfigurationDoesNotPreventConstructionButRejectsNewPayment() {
        var unavailable = new VnpaySandboxAdapter(new WalletTopUpProperties("", "", "", 5000, 5000000));
        assertThatThrownBy(() -> unavailable.validateNewAmount(50000)).isInstanceOf(ApplicationException.class);
        assertThatThrownBy(() -> adapter.validateNewAmount(4999)).isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> adapter.validateNewAmount(5000001)).isInstanceOf(RequestValidationException.class);
        assertThat(new WalletTopUpProperties("TESTCODE", SECRET, RETURN, 5000, 5000000).toString()).doesNotContain(SECRET, RETURN);
    }

    private void assertRejected(String query, String code) {
        assertThatThrownBy(() -> adapter.verify(query, NOW)).isInstanceOfSatisfying(VnpaySandboxAdapter.RejectedIpn.class,
                error -> assertThat(error.response().RspCode()).isEqualTo(code));
    }
}
