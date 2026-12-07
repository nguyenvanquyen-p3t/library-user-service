package com.library.userservice.wallet.web;

import com.library.userservice.wallet.dto.VnpayIpnResponse;
import com.library.userservice.wallet.service.VnpayIpnService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
public class VnpayIpnController {
    public static final String PATH = "/api/v1/payments/vnpay/top-ups/ipn";
    private final VnpayIpnService service;
    private final Clock clock;
    public VnpayIpnController(VnpayIpnService service, Clock clock) { this.service = service; this.clock = clock; }

    @GetMapping(value = PATH, produces = "application/json")
    public VnpayIpnResponse receive(HttpServletRequest request) {
        var receivedAt = clock.instant();
        return service.receive(request.getQueryString(), receivedAt);
    }
}
