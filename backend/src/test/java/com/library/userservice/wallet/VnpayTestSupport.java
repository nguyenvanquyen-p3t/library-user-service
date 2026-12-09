package com.library.userservice.wallet;

import com.library.userservice.wallet.payment.VnpaySandboxAdapter.Purpose;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class VnpayTestSupport {
    static final String SECRET = "sandbox-test-secret";
    static final String RETURN = "https://client.example.com/result?a=1&b=two+words";
    static TreeMap<String, String> fields(UUID id, Instant paidAt, String transaction, long amount) {
        return fields(Purpose.WT, id, paidAt, transaction, amount);
    }
    static TreeMap<String, String> fields(Purpose purpose, UUID id, Instant paidAt, String transaction, long amount) {
        var fields = new TreeMap<String, String>();
        fields.put("vnp_TmnCode", "TESTCODE"); fields.put("vnp_TxnRef", purpose.reference(id));
        fields.put("vnp_OrderInfo", purpose.orderInfo(id)); fields.put("vnp_BankCode", "NCB");
        fields.put("vnp_Amount", Long.toString(amount * 100)); fields.put("vnp_ResponseCode", "00");
        fields.put("vnp_TransactionStatus", "00"); fields.put("vnp_TransactionNo", transaction);
        fields.put("vnp_PayDate", DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withZone(ZoneOffset.ofHours(7)).format(paidAt));
        return fields;
    }
    static String signed(Map<String, String> fields) {
        try {
            String data = new TreeMap<>(fields).entrySet().stream().map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
                    .collect(Collectors.joining("&"));
            var mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return data + "&vnp_SecureHash=" + HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) { throw new AssertionError(exception); }
    }
    static String enc(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
}
