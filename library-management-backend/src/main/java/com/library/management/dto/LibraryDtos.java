package com.library.management.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

public final class LibraryDtos {
    private LibraryDtos() {}

    public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
    ) {
        public static <E, D> PageResponse<D> from(Page<E> p, Function<E, D> mapper) {
            return new PageResponse<>(
                p.getContent().stream().map(mapper).toList(),
                p.getNumber(),
                p.getSize(),
                p.getTotalElements(),
                p.getTotalPages(),
                p.isLast()
            );
        }
    }

    // --- Auth & Users ---
    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {}
    public record ResetPasswordRequest(@NotBlank String newPassword) {}

    public record UserInfo(
        Long id,
        String username,
        String fullName,
        String email,
        String roleCode,
        String roleName,
        List<String> permissions,
        boolean active,
        boolean locked,
        boolean passwordChangeRequired,
        Long memberId,
        String memberCode
    ) {}

    public record LoginResponse(
        String token,
        long expiresInMs,
        UserInfo user
    ) {}

    public record UserCreateRequest(
        @NotBlank String username,
        @NotBlank String password,
        @NotBlank String fullName,
        String email,
        @NotBlank String roleCode
    ) {}

    // --- Catalog & Copies ---
    public record TitleUpsertRequest(
        String isbn13,
        @NotBlank String title,
        String subtitle,
        @NotBlank String authors,
        String publisher,
        String edition,
        Integer pubYear,
        String language,
        Integer pages,
        String department,
        String subject,
        String callNumber,
        String category
    ) {}

    public record CopyCreateRequest(
        @NotNull Long titleId,
        int quantity,
        String startingAccessionNo,
        String rackLocation,
        String vendorName,
        String invoiceNo,
        BigDecimal price,
        String circulationType,
        String notes
    ) {}

    public record CopyUpdateRequest(
        String rackLocation,
        String circulationType,
        String conditionStatus,
        String status,
        String notes
    ) {}

    public record CopyView(
        Long id,
        Long titleId,
        String title,
        String authors,
        String callNumber,
        String accessionNo,
        String barcode,
        String rackLocation,
        String vendorName,
        String invoiceNo,
        BigDecimal price,
        String circulationType,
        String conditionStatus,
        String status,
        String notes
    ) {}

    public record TitleView(
        Long id,
        String isbn13,
        String title,
        String subtitle,
        String authors,
        String publisher,
        String edition,
        Integer pubYear,
        String language,
        Integer pages,
        String department,
        String subject,
        String callNumber,
        String category,
        long totalCopies,
        long availableCopies,
        long lendableTotalCopies,
        long lendableAvailableCopies,
        long issuedCopies,
        long reservedCopies,
        String primaryRack
    ) {}

    // --- Members & Categories ---
    public record CategoryUpsertRequest(
        @NotBlank String code,
        @NotBlank String name,
        int maxBooks,
        int loanDays,
        int maxRenewals,
        BigDecimal dailyFineAmount,
        int graceDays,
        BigDecimal maxFineCap
    ) {}

    public record MemberUpsertRequest(
        @NotBlank String memberCode,
        String barcode,
        @NotBlank String fullName,
        @NotBlank String categoryCode,
        String department,
        String batchYear,
        String semesterOrYear,
        String mobile,
        String email,
        String status,
        boolean createLogin,
        String initialPassword
    ) {}

    public record MemberView(
        Long id,
        String memberCode,
        String barcode,
        String fullName,
        String categoryCode,
        String categoryName,
        int maxBooks,
        int loanDays,
        String department,
        String batchYear,
        String semesterOrYear,
        String mobile,
        String email,
        String status,
        boolean hasLogin,
        Long userId,
        boolean loginLocked,
        long activeLoans,
        BigDecimal unpaidFines,
        BigDecimal depositBalance,
        String subscriptionStatus,
        LocalDate subscriptionValidTo
    ) {}

    public record CsvImportResult(
        int totalRows,
        int importedCount,
        int skippedCount,
        int loginsCreated,
        List<String> errors
    ) {}

    public record BatchPromoteRequest(
        @NotBlank String currentBatchYear,
        String newBatchYear,
        String newSemesterOrYear,
        boolean markGraduated
    ) {}

    // --- Circulation & Reservations ---
    public record IssueBookRequest(
        @NotBlank String memberCodeOrBarcode,
        @NotBlank String copyBarcodeOrAccession,
        String remarks
    ) {}

    public record ReturnBookRequest(
        @NotBlank String copyBarcodeOrAccession,
        String conditionStatus,
        BigDecimal damageFineAmount,
        String remarks
    ) {}

    public record RenewBookRequest(@NotNull Long txnId) {}

    public record ReserveBookRequest(
        @NotNull Long titleId,
        String memberCodeOrBarcode
    ) {}

    public record CirculationTxnView(
        Long id,
        String txnNo,
        Long copyId,
        String accessionNo,
        String copyBarcode,
        Long titleId,
        String bookTitle,
        String authors,
        String rackLocation,
        Long memberId,
        String memberCode,
        String memberName,
        String categoryCode,
        LocalDateTime issuedAt,
        LocalDate dueDate,
        LocalDateTime returnedAt,
        int renewalCount,
        int maxRenewals,
        String status,
        long overdueDays,
        BigDecimal estimatedFine,
        String issuedBy,
        String returnedTo,
        String remarks
    ) {}

    public record ReturnResultView(
        CirculationTxnView transaction,
        FineView fineGenerated,
        String allocatedReservationMember
    ) {}

    public record ReservationView(
        Long id,
        Long titleId,
        String bookTitle,
        String authors,
        Long memberId,
        String memberCode,
        String memberName,
        LocalDateTime requestedAt,
        String allocatedAccessionNo,
        LocalDateTime holdExpiresAt,
        String status
    ) {}

    // --- Fines, Clearance, Audit, Gate & Dashboard ---
    public record FineView(
        Long id,
        String fineNo,
        Long txnId,
        String txnNo,
        String bookTitle,
        String accessionNo,
        Long memberId,
        String memberCode,
        String memberName,
        String fineType,
        BigDecimal assessedAmount,
        BigDecimal paidAmount,
        BigDecimal waivedAmount,
        BigDecimal balanceAmount,
        String waiveReason,
        String status,
        String receiptNo,
        String paymentMode,
        LocalDateTime settledAt,
        LocalDateTime createdAt
    ) {}

    public record FinePayRequest(@NotNull BigDecimal amount, String paymentMode) {}
    public record FineWaiveRequest(@NotBlank String reason, BigDecimal amount) {}

    public record ClearanceCheckView(
        Long memberId,
        String memberCode,
        String memberName,
        String department,
        String batchYear,
        boolean eligible,
        long activeLoansCount,
        BigDecimal unpaidFinesTotal,
        BigDecimal depositBalance,
        String subscriptionStatus,
        LocalDate subscriptionValidTo,
        List<CirculationTxnView> activeLoans,
        List<FineView> unpaidFines,
        List<ClearanceCertificateView> certificates
    ) {}

    public record ClearanceCertificateView(
        Long id,
        String certificateNo,
        Long memberId,
        String memberCode,
        String memberName,
        LocalDateTime issuedAt,
        String issuedBy,
        BigDecimal refundedDepositAmount,
        String remarks
    ) {}

    public record ClearanceIssueRequest(String remarks, boolean refundDeposit, String refundMode) {}

    // --- Fee Plans, Caution Deposits & Subscriptions ---
    public record FeePlanRequest(
        @NotBlank String code,
        @NotBlank String name,
        @NotBlank String feeType,
        String categoryCode,
        @NotNull BigDecimal amount,
        Integer durationDays,
        boolean refundable,
        boolean blocksCirculation,
        boolean active
    ) {}

    public record FeePlanView(
        Long id,
        String code,
        String name,
        String feeType,
        String categoryCode,
        BigDecimal amount,
        Integer durationDays,
        boolean refundable,
        boolean blocksCirculation,
        boolean active
    ) {}

    public record DepositCollectRequest(
        @NotBlank String memberCodeOrBarcode,
        @NotNull BigDecimal amount,
        String entryType,
        String paymentMode,
        String referenceNo,
        String remarks
    ) {}

    public record DepositRefundRequest(
        @NotBlank String memberCodeOrBarcode,
        String paymentMode,
        String referenceNo,
        String remarks
    ) {}

    public record DepositLedgerView(
        Long id,
        String entryNo,
        Long memberId,
        String memberCode,
        String memberName,
        String entryType,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String paymentMode,
        String referenceNo,
        String receiptNo,
        String remarks,
        String createdBy,
        LocalDateTime createdAt
    ) {}

    public record SubscriptionCollectRequest(
        @NotBlank String memberCodeOrBarcode,
        @NotNull Long planId,
        LocalDate validFrom,
        LocalDate validTo,
        BigDecimal amountPaid,
        String paymentMode,
        String referenceNo
    ) {}

    public record SubscriptionView(
        Long id,
        String receiptNo,
        Long memberId,
        String memberCode,
        String memberName,
        Long planId,
        String planCode,
        String planName,
        LocalDate validFrom,
        LocalDate validTo,
        BigDecimal amountPaid,
        String paymentMode,
        String referenceNo,
        String status,
        String collectedBy,
        LocalDateTime collectedAt
    ) {}

    public record MemberFinancialSummaryView(
        BigDecimal depositBalance,
        String subscriptionStatus,
        LocalDate subscriptionValidTo,
        List<DepositLedgerView> depositLedger,
        List<SubscriptionView> subscriptions
    ) {}

    public record FeeCollectionSummaryView(
        BigDecimal totalDepositsCollected,
        BigDecimal totalDepositsRefunded,
        BigDecimal netDepositsHeld,
        BigDecimal totalSubscriptionsCollected,
        BigDecimal totalFinesCollected,
        BigDecimal totalUnpaidFines
    ) {}

    public record StockAuditCreateRequest(@NotBlank String auditName) {}
    public record StockAuditScanRequest(@NotBlank String copyBarcodeOrAccession) {}

    public record StockAuditView(
        Long id,
        String auditName,
        LocalDateTime startedAt,
        LocalDateTime closedAt,
        String startedBy,
        String status,
        int totalExpected,
        int totalFound,
        int totalMissing
    ) {}

    public record StockAuditDetailView(
        StockAuditView summary,
        List<CopyView> scannedCopies,
        List<CopyView> missingCopies
    ) {}

    public record GateScanRequest(@NotBlank String memberCodeOrBarcode, String deviceLabel) {}

    public record GateLogView(
        Long id,
        Long memberId,
        String memberCode,
        String memberName,
        String department,
        LocalDateTime entryAt,
        LocalDateTime exitAt,
        String deviceLabel
    ) {}

    public record DashboardSummaryView(
        long totalTitles,
        long totalCopies,
        long availableCopies,
        long issuedCopies,
        long activeMembers,
        long studentLogins,
        long activeLoans,
        long overdueLoans,
        long activeReservations,
        long readingRoomInside,
        BigDecimal totalUnpaidFines,
        BigDecimal totalCollectedFines,
        BigDecimal netDepositsHeld,
        BigDecimal totalSubscriptionsCollected
    ) {}
}
