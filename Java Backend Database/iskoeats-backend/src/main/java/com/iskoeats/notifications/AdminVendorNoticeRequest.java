package com.iskoeats.notifications;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminVendorNoticeRequest(
    @NotBlank @Size(max = 4000) String message
) {
}
