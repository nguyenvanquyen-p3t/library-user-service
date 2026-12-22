package com.library.userservice.security;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import java.security.MessageDigest;
import java.util.EnumMap;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

public final class InternalApiKeyAuthenticator {
    public static final String HEADER = "X-Internal-Api-Key";
    private final EnumMap<InternalService, byte[]> incoming = new EnumMap<>(InternalService.class);

    public InternalApiKeyAuthenticator(InternalApiKeyProperties keys, String adminUrl) {
        var distinct = new HashSet<String>();
        incoming.put(InternalService.GATEWAY, required("GATEWAY_TO_USER_KEY", keys.gateway(), distinct));
        incoming.put(InternalService.BORROW, required("BORROW_TO_USER_KEY", keys.borrow(), distinct));
        incoming.put(InternalService.BOOK, required("BOOK_TO_USER_KEY", keys.book(), distinct));
        incoming.put(InternalService.ADMIN, required("ADMIN_TO_USER_KEY", keys.admin(), distinct));
        if (!adminUrl.isBlank() || (keys.userToAdmin() != null && !keys.userToAdmin().isEmpty()))
            required("USER_TO_ADMIN_KEY", keys.userToAdmin(), distinct);
    }

    private static byte[] required(String name, String value, Set<String> distinct) {
        if (value == null || value.isBlank()) throw new IllegalStateException("Thiếu cấu hình " + name);
        byte[] decoded = decode(value);
        if (decoded == null) throw new IllegalStateException(name + " phải gồm đúng 64 ký tự Hex");
        if (!distinct.add(HexFormat.of().formatHex(decoded))) throw new IllegalStateException(name + " trùng khóa của chiều gọi khác");
        return decoded;
    }

    private static byte[] decode(String value) {
        if (value.length() != 64) return null;
        try {
            return HexFormat.of().parseHex(value);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    InternalService authenticate(Enumeration<String> headers) {
        if (!headers.hasMoreElements()) throw new ApplicationException(ErrorCode.AUTHENTICATION_REQUIRED);
        byte[] presented = decode(headers.nextElement());
        if (headers.hasMoreElements() || presented == null)
            throw new ApplicationException(ErrorCode.INTERNAL_API_KEY_INVALID);
        InternalService caller = null;
        for (var entry : incoming.entrySet()) {
            if (MessageDigest.isEqual(entry.getValue(), presented)) caller = entry.getKey();
        }
        if (caller == null) throw new ApplicationException(ErrorCode.INTERNAL_API_KEY_INVALID);
        return caller;
    }
}
