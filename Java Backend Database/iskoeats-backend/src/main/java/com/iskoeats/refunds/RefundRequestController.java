package com.iskoeats.refunds;

import com.iskoeats.auth.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class RefundRequestController {
    private final RefundRequestService requests;

    public RefundRequestController(RefundRequestService requests) {
        this.requests = requests;
    }

    @PostMapping("/customer/refund-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RefundRequestResponse create(
        @AuthenticationPrincipal AccountPrincipal principal,
        @Valid @RequestBody RefundRequestCreate request
    ) {
        return requests.create(principal.account(), request);
    }

    @GetMapping("/vendor/refund-requests")
    public List<RefundRequestResponse> vendorRequests(
        @AuthenticationPrincipal AccountPrincipal principal
    ) {
        return requests.listForVendor(principal.account());
    }
}
