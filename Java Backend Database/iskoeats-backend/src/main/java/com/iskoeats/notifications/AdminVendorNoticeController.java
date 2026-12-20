package com.iskoeats.notifications;

import com.iskoeats.auth.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class AdminVendorNoticeController {
    private final AdminVendorNoticeService notices;

    public AdminVendorNoticeController(AdminVendorNoticeService notices) {
        this.notices = notices;
    }

    @PostMapping("/admin/vendors/{vendorId}/notices")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminVendorNoticeResponse sendToVendor(
        @PathVariable Long vendorId,
        @Valid @RequestBody AdminVendorNoticeRequest request
    ) {
        return notices.sendToVendor(vendorId, request);
    }

    @GetMapping("/vendor/notices")
    public List<AdminVendorNoticeResponse> vendorNotices(
        @AuthenticationPrincipal AccountPrincipal principal
    ) {
        return notices.listForVendor(principal.account().getId());
    }

    @DeleteMapping("/vendor/notices/{noticeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismissVendorNotice(
        @AuthenticationPrincipal AccountPrincipal principal,
        @PathVariable Long noticeId
    ) {
        notices.dismiss(principal.account().getId(), noticeId);
    }
}
