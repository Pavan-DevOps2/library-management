package com.library.management.controller;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.LibMember;
import com.library.management.service.LibCirculationService;
import com.library.management.service.LibFeeService;
import com.library.management.service.LibFineAndClearanceService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class LibFeeController {
    private final LibFeeService feeService;
    private final LibCirculationService circulationService;
    private final LibFineAndClearanceService fineService;

    public LibFeeController(
        LibFeeService feeService,
        LibCirculationService circulationService,
        LibFineAndClearanceService fineService
    ) {
        this.feeService = feeService;
        this.circulationService = circulationService;
        this.fineService = fineService;
    }

    @GetMapping("/api/library/fees/plans")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_STUDENT_SELF')")
    public List<FeePlanView> listPlans(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return feeService.listPlans(activeOnly);
    }

    @PostMapping("/api/library/fees/plans")
    @PreAuthorize("hasAuthority('LIBRARY_MEMBER_MANAGE')")
    public FeePlanView upsertPlan(@Valid @RequestBody FeePlanRequest request) {
        return feeService.upsertPlan(request);
    }

    @GetMapping("/api/library/fees/summary")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_REPORTS')")
    public FeeCollectionSummaryView summary() {
        return feeService.getCollectionSummary();
    }

    @GetMapping("/api/library/fees/deposits")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_REPORTS')")
    public PageResponse<DepositLedgerView> listDeposits(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return feeService.listDeposits(page, size);
    }

    @PostMapping("/api/library/fees/deposits/collect")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public DepositLedgerView collectDeposit(@Valid @RequestBody DepositCollectRequest request) {
        return feeService.collectDeposit(request);
    }

    @PostMapping("/api/library/fees/deposits/refund")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public DepositLedgerView refundDeposit(@Valid @RequestBody DepositRefundRequest request) {
        return feeService.refundAllDeposit(request);
    }

    @GetMapping("/api/library/fees/subscriptions")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_REPORTS')")
    public PageResponse<SubscriptionView> listSubscriptions(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return feeService.listSubscriptions(page, size);
    }

    @PostMapping("/api/library/fees/subscriptions/collect")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public SubscriptionView collectSubscription(@Valid @RequestBody SubscriptionCollectRequest request) {
        return feeService.collectSubscription(request);
    }

    @GetMapping("/api/library/fees/member/{memberId}")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_MEMBER_MANAGE')")
    public MemberFinancialSummaryView memberSummary(@PathVariable Long memberId) {
        return feeService.getMemberFinancialSummary(memberId);
    }

    @PostMapping("/api/library/fines/settle-from-deposit")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public List<FineView> settleAllFromDeposit(@RequestParam String code) {
        return fineService.settleAllUnpaidFinesFromDeposit(code);
    }

    @GetMapping("/api/library/student/financials")
    @PreAuthorize("hasAuthority('LIBRARY_STUDENT_SELF')")
    public MemberFinancialSummaryView myFinancials() {
        LibMember me = circulationService.getCurrentStudentMember();
        return feeService.getMemberFinancialSummary(me.getId());
    }
}
