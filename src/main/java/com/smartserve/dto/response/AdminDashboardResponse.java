package com.smartserve.dto.response;

public record AdminDashboardResponse(CustomerStatistics customers, ProviderStatistics providers,
        VerificationStatistics verification, AccountStatistics accounts) {
    public record CustomerStatistics(long total, long active, long suspended) { }
    public record ProviderStatistics(long total, long pending, long approved, long rejected, long suspended) { }
    public record VerificationStatistics(long totalDocuments, long pendingDocuments, long approvedDocuments, long rejectedDocuments) { }
    public record AccountStatistics(long totalUsers, long activeAccounts, long suspendedAccounts) { }
}
