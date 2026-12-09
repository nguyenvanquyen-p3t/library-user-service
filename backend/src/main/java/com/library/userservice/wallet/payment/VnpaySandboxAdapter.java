package com.library.userservice.wallet.payment;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.api.FieldViolation;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.common.validation.ValidationCode;
import com.library.userservice.wallet.dto.VnpayIpnResponse;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class VnpaySandboxAdapter {
    public static final String PAYMENT_URL = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
    private static final ZoneOffset ZONE = ZoneOffset.ofHours(7);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Set<String> FAILURES = Set.of("09", "10", "12", "13", "51", "65", "75", "79", "99");
    private final WalletTopUpProperties properties;

    public VnpaySandboxAdapter(WalletTopUpProperties properties) { this.properties = properties; }

    private boolean signingReady() {
        return properties.merchantCode() != null && properties.merchantCode().matches("[a-zA-Z0-9]{8}")
                && properties.hashSecret() != null && !properties.hashSecret().isBlank();
    }

    public void validateNewAmount(long amount) {
        validatePaymentConfiguration();
        if (!amountAllowed(amount))
            throw new RequestValidationException(List.of(new FieldViolation("amount", ValidationCode.OUT_OF_RANGE)));
    }

    public void validatePaymentConfiguration() {
        boolean ready = signingReady() && properties.minAmount() > 0
                && properties.maxAmount() >= properties.minAmount() && properties.maxAmount() <= 9_999_999_999L;
        try {
            var url = URI.create(properties.returnUrl());
            ready &= ("https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme()))
                    && url.getHost() != null && url.getFragment() == null && url.getUserInfo() == null;
        } catch (IllegalArgumentException | NullPointerException exception) { ready = false; }
        if (!ready) throw new ApplicationException(ErrorCode.SERVICE_UNAVAILABLE);
    }

    public boolean amountAllowed(long amount) {
        return amount >= properties.minAmount() && amount <= properties.maxAmount();
    }

    public String source() { return "VNPAY:SANDBOX:" + properties.merchantCode(); }

    public enum Purpose {
        WT("Nap vi "), MP("Mua VIP ");

        private final String description;
        Purpose(String description) { this.description = description; }
        public String reference(UUID id) { return name() + compactId(id); }
        public String orderInfo(UUID id) { return description + compactId(id); }
        private static String compactId(UUID id) { return id.toString().replace("-", ""); }
    }

    public String paymentUrl(Purpose purpose, UUID id, long amount, Instant createdAt, Instant expiresAt, String ip) {
        var fields = new TreeMap<String, String>();
        fields.put("vnp_Version", "2.1.0"); fields.put("vnp_Command", "pay");
        fields.put("vnp_TmnCode", properties.merchantCode()); fields.put("vnp_CurrCode", "VND");
        fields.put("vnp_TxnRef", purpose.reference(id)); fields.put("vnp_OrderInfo", purpose.orderInfo(id));
        fields.put("vnp_OrderType", "other"); fields.put("vnp_Locale", "vn"); fields.put("vnp_BankCode", "VNBANK");
        fields.put("vnp_Amount", Long.toString(Math.multiplyExact(amount, 100)));
        fields.put("vnp_CreateDate", DATE.format(createdAt.atOffset(ZONE)));
        fields.put("vnp_ExpireDate", DATE.format(expiresAt.atOffset(ZONE)));
        fields.put("vnp_ReturnUrl", properties.returnUrl()); fields.put("vnp_IpAddr", ip);
        String data = canonical(fields);
        return PAYMENT_URL + "?" + data + "&vnp_SecureHash=" + HexFormat.of().formatHex(sign(data));
    }

    public VerifiedIpn verify(String query, Instant receivedAt) {
        var fields = parse(query);
        String hash = fields.remove("vnp_SecureHash");
        fields.remove("vnp_SecureHashType");
        if (hash == null || !hash.matches("[0-9a-fA-F]{128}")) throw rejected("97", "Invalid signature");
        if (!signingReady()) throw rejected("99", "Payment configuration unavailable");
        if (!MessageDigest.isEqual(HexFormat.of().parseHex(hash), sign(canonical(fields))))
            throw rejected("97", "Invalid signature");
        try { return verifiedFields(fields, receivedAt); }
        catch (RejectedIpn rejected) {
            // Chỉ giữ tham chiếu có định dạng an toàn sau khi chữ ký đã đúng.
            rejected.context = new RejectionContext(safe(fields, "vnp_TxnRef", "(WT|MP)[0-9a-f]{32}"), source(),
                    safe(fields, "vnp_TransactionNo", "[0-9]{1,15}"), safe(fields, "vnp_Amount", "[0-9]{1,12}"),
                    safe(fields, "vnp_ResponseCode", "[0-9]{2}"), safe(fields, "vnp_TransactionStatus", "[0-9]{2}"),
                    safe(fields, "vnp_PayDate", "[0-9]{14}"), receivedAt);
            throw rejected;
        }
    }

    private VerifiedIpn verifiedFields(Map<String, String> fields, Instant receivedAt) {
        if (!properties.merchantCode().equals(required(fields, "vnp_TmnCode")))
            throw rejected("99", "Invalid merchant");
        String ref = required(fields, "vnp_TxnRef");
        if (!ref.matches("(WT|MP)[0-9a-f]{32}")) throw rejected("01", "Order not found");
        var purpose = Purpose.valueOf(ref.substring(0, 2));
        String hex = ref.substring(2);
        UUID id = UUID.fromString(hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-"
                + hex.substring(12, 16) + "-" + hex.substring(16, 20) + "-" + hex.substring(20));
        if (!purpose.orderInfo(id).equals(required(fields, "vnp_OrderInfo"))) throw rejected("99", "Invalid order information");
        required(fields, "vnp_BankCode");
        String rawAmount = fields.get("vnp_Amount");
        if (rawAmount == null) throw rejected("99", "Input data required");
        if (!rawAmount.matches("[0-9]{1,12}")) throw rejected("04", "Invalid amount");
        long gatewayAmount = Long.parseLong(rawAmount);
        if (gatewayAmount <= 0 || gatewayAmount % 100 != 0) throw rejected("04", "Invalid amount");
        if (fields.containsKey("vnp_CurrCode") && !"VND".equals(fields.get("vnp_CurrCode")))
            throw rejected("99", "Invalid currency");
        String response = required(fields, "vnp_ResponseCode"), status = required(fields, "vnp_TransactionStatus");
        if (!response.matches("[0-9]{2}") || !status.matches("[0-9]{2}")) throw rejected("99", "Invalid result");
        String transaction = fields.get("vnp_TransactionNo");
        if (transaction != null && !transaction.matches("[0-9]{1,15}")) throw rejected("99", "Invalid transaction number");
        String outcome = outcome(response, status);
        Instant paidAt = null;
        String date = fields.get("vnp_PayDate");
        if (date != null && !date.isEmpty()) {
            try {
                if (!date.matches("[0-9]{14}")) throw new IllegalArgumentException();
                paidAt = LocalDateTime.parse(date, DATE).toInstant(ZONE);
            } catch (IllegalArgumentException | java.time.DateTimeException exception) {
                throw rejected("99", "Invalid payment date");
            }
        }
        if ("SUCCEEDED".equals(outcome) && (transaction == null || "0".equals(transaction)
                || paidAt == null || paidAt.isAfter(receivedAt))) throw rejected("99", "Payment evidence required");
        return new VerifiedIpn(purpose, id, source(), transaction, gatewayAmount / 100, response, status, outcome, paidAt, receivedAt);
    }

    private static String outcome(String response, String status) {
        if ("00".equals(response) && "00".equals(status)) return "SUCCEEDED";
        if ("02".equals(status)) {
            if ("24".equals(response)) return "CANCELLED";
            if ("11".equals(response)) return "EXPIRED";
            if (FAILURES.contains(response)) return "FAILED";
        }
        return null;
    }

    private static String required(Map<String, String> fields, String name) {
        var value = fields.get(name);
        if (value == null || value.isEmpty()) throw rejected("99", "Input data required");
        return value;
    }

    private static String safe(Map<String, String> fields, String name, String pattern) {
        String value = fields.get(name);
        return value != null && value.matches(pattern) ? value : null;
    }

    private byte[] sign(String data) {
        try {
            var mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(properties.hashSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException exception) { throw new IllegalStateException("Payment signature unavailable"); }
    }

    private static String canonical(Map<String, String> fields) {
        return new TreeMap<>(fields).entrySet().stream().map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    private static TreeMap<String, String> parse(String query) {
        var fields = new TreeMap<String, String>();
        var names = new java.util.HashSet<String>();
        if (query == null || query.isEmpty()) return fields;
        for (String pair : query.split("&", -1)) {
            int separator = pair.indexOf('=');
            if (separator <= 0) throw rejected("99", "Invalid query");
            String name = decode(pair.substring(0, separator)), value = decode(pair.substring(separator + 1));
            if (!names.add(name)) throw rejected("99", "Duplicate parameter");
            if (name.startsWith("vnp_")) fields.put(name, value);
        }
        return fields;
    }

    private static String decode(String value) {
        try {
            var bytes = new ByteArrayOutputStream();
            for (int index = 0; index < value.length(); index++) {
                char c = value.charAt(index);
                if (c == '%') {
                    if (index + 2 >= value.length()) throw new IllegalArgumentException();
                    int high = Character.digit(value.charAt(++index), 16), low = Character.digit(value.charAt(++index), 16);
                    if (high < 0 || low < 0) throw new IllegalArgumentException();
                    bytes.write(high * 16 + low);
                } else {
                    if (c > 127) throw new IllegalArgumentException();
                    bytes.write(c == '+' ? ' ' : c);
                }
            }
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        } catch (IllegalArgumentException | java.nio.charset.CharacterCodingException exception) {
            throw rejected("99", "Invalid query encoding");
        }
    }

    private static RejectedIpn rejected(String code, String message) { return new RejectedIpn(code, message); }
    public static class RejectedIpn extends RuntimeException {
        private final VnpayIpnResponse response;
        private RejectionContext context;
        public RejectedIpn(String code, String message) { super(message); response = new VnpayIpnResponse(code, message); }
        public VnpayIpnResponse response() { return response; }
        public RejectionContext context() { return context; }
    }
    public record RejectionContext(String reference, String source, String transaction, String gatewayAmount,
            String responseCode, String transactionStatus, String payDate, Instant receivedAt) {}
    public record VerifiedIpn(Purpose purpose, UUID orderId, String source, String transaction, long amount,
            String responseCode, String transactionStatus, String outcome, Instant paidAt, Instant receivedAt) {
        public boolean paidWithin(Instant createdAt, Instant expiresAt) {
            return !paidAt.isBefore(createdAt) && paidAt.isBefore(expiresAt);
        }
    }
}
