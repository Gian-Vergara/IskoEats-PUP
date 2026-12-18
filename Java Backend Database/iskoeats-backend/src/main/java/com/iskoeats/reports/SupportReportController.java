package com.iskoeats.reports;

import com.iskoeats.auth.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class SupportReportController {
    private final SupportReportService reports;

    public SupportReportController(SupportReportService reports) {
        this.reports = reports;
    }

    @PostMapping("/reports")
    public SupportReportResponse createReport(
        @AuthenticationPrincipal AccountPrincipal principal,
        @Valid @RequestBody SupportReportRequest request
    ) {
        return reports.create(principal.account(), request);
    }

    @GetMapping("/admin/reports")
    public List<SupportReportResponse> adminReports() {
        return reports.list();
    }

    @DeleteMapping("/admin/reports/{id}")
    public void deleteReport(@PathVariable Long id) {
        reports.delete(id);
    }
}
