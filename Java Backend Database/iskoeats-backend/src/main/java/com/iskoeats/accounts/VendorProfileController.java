package com.iskoeats.accounts;

import com.iskoeats.auth.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vendor/profile")
public class VendorProfileController {
    private final VendorProfileService profiles;

    public VendorProfileController(VendorProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public VendorProfileResponse getProfile(@AuthenticationPrincipal AccountPrincipal principal) {
        return profiles.get(principal.account());
    }

    @PutMapping
    public VendorProfileResponse updateProfile(
        @AuthenticationPrincipal AccountPrincipal principal,
        @Valid @RequestBody VendorProfileRequest request
    ) {
        return profiles.update(principal.account(), request);
    }
}
