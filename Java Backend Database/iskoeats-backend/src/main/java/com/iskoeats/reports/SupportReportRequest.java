package com.iskoeats.reports;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupportReportRequest(
    @NotBlank @Size(max = 100) String type,
    @NotBlank @Size(max = 4000) String message
) {
}
