package com.library.userservice.wallet.dto;

public record VnpayIpnResponse(String RspCode, String Message) {
    public static VnpayIpnResponse confirmed() { return new VnpayIpnResponse("00", "Confirm Success"); }
}
