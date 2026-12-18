package com.iskoeats.reports;

public record SupportReportResponse(
    Long id,
    String senderName,
    String senderEmail,
    String senderRole,
    String stallName,
    String type,
    String message,
    java.time.Instant createdAt
) {
    public static SupportReportResponse from(SupportReport report) {
        return new SupportReportResponse(
            report.getId(),
            report.getSenderName(),
            report.getSenderEmail(),
            report.getSenderRole().name(),
            report.getStallName(),
            report.getType(),
            report.getMessage(),
            report.getCreatedAt()
        );
    }
}
