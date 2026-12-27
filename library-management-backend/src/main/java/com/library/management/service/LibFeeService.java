package com.library.management.service;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.*;
import com.library.management.repository.*;
import com.library.management.security.SecurityUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;

@Service
public class LibFeeService {
    private final LibFeePlanRepository planRepository;
    private final LibMemberDepositLedgerRepository depositRepository;
    private final LibMemberSubscriptionRepository subscriptionRepository;
    private final LibMemberRepository memberRepository;
    private final LibCirculationTxnRepository txnRepository;
    private final LibFineRepository fineRepository;
    private final LibSequenceService sequenceService;

    public LibFeeService(
        LibFeePlanRepository planRepository,
        LibMemberDepositLedgerRepository depositRepository,
        LibMemberSubscriptionRepository subscriptionRepository,
        LibMemberRepository memberRepository,
        LibCirculationTxnRepository txnRepository,
        LibFineRepository fineRepository,
        LibSequenceService sequenceService
    ) {
        this.planRepository = planRepository;
        this.depositRepository = depositRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.memberRepository = memberRepository;
        this.txnRepository = txnRepository;
        this.fineRepository = fineRepository;
        this.sequenceService = sequenceService;
    }

    @Transactional(readOnly = true)
    public List<FeePlanView> listPlans(boolean activeOnly) {
        List<LibFeePlan> plans = activeOnly
            ? planRepository.findByActiveTrueOrderByFeeTypeAscCodeAsc()
            : planRepository.findAll(Sort.by(Sort.Direction.ASC, "feeType", "code"));
        return plans.stream().map(this::toPlanView).toList();
    }

    @Transactional
    public FeePlanView upsertPlan(FeePlanRequest req) {
        String code = req.code().trim().toUpperCase();
        LibFeePlan plan = planRepository.findByCodeIgnoreCase(code).orElseGet(LibFeePlan::new);
        plan.setCode(code);
        plan.setName(req.name().trim());
        plan.setFeeType(req.feeType().trim().toUpperCase());
        plan.setCategoryCode(req.categoryCode() != null && !req.categoryCode().isBlank()
            ? req.categoryCode().trim().toUpperCase() : null);
        plan.setAmount(req.amount().max(BigDecimal.ZERO));
        plan.setDurationDays(req.durationDays());
        plan.setRefundable(req.refundable());
        plan.setBlocksCirculation(req.blocksCirculation());
        plan.setActive(req.active());
        return toPlanView(planRepository.save(plan));
    }

    @Transactional(readOnly = true)
    public BigDecimal getDepositBalance(Long memberId) {
        BigDecimal bal = depositRepository.getBalanceByMemberId(memberId);
        return bal != null ? bal : BigDecimal.ZERO;
    }

    @Transactional(readOnly = true)
    public SubscriptionStatusInfo getSubscriptionStatusInfo(Long memberId, String categoryCode) {
        LocalDate today = LocalDate.now();
        List<LibMemberSubscription> active = subscriptionRepository.findActiveValidOn(memberId, today);
        if (!active.isEmpty()) {
            return new SubscriptionStatusInfo("ACTIVE", active.get(0).getValidTo(), false);
        }
        boolean required = isSubscriptionMandatoryForCategory(categoryCode);
        LibMemberSubscription latest = subscriptionRepository
            .findFirstByMemberIdAndStatusOrderByValidToDesc(memberId, "ACTIVE")
            .orElse(null);
        if (latest != null) {
            return new SubscriptionStatusInfo("EXPIRED", latest.getValidTo(), required);
        }
        return new SubscriptionStatusInfo(required ? "NOT_SUBSCRIBED" : "NOT_REQUIRED", null, required);
    }

    public boolean isSubscriptionMandatoryForCategory(String categoryCode) {
        List<LibFeePlan> blockingPlans = planRepository.findByFeeTypeAndActiveTrueAndBlocksCirculationTrue("SUBSCRIPTION");
        return blockingPlans.stream().anyMatch(p ->
            p.getCategoryCode() == null || p.getCategoryCode().equalsIgnoreCase(categoryCode)
        );
    }

    @Transactional(readOnly = true)
    public void enforceActiveSubscriptionIfRequired(LibMember member) {
        SubscriptionStatusInfo info = getSubscriptionStatusInfo(member.getId(), member.getCategory().getCode());
        if (info.mandatory() && !"ACTIVE".equals(info.status())) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Library subscription is " + info.status()
                    + (info.validTo() != null ? " (expired " + info.validTo() + ")" : "")
                    + ". Renew library subscription to issue, renew, or reserve books."
            );
        }
    }

    @Transactional
    public DepositLedgerView collectDeposit(DepositCollectRequest req) {
        if (req.amount() == null || req.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Deposit amount must be greater than zero");
        }
        LibMember member = memberRepository.findByMemberCodeOrBarcode(req.memberCodeOrBarcode().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found: " + req.memberCodeOrBarcode()));
        String entryType = req.entryType() != null && !req.entryType().isBlank()
            ? req.entryType().trim().toUpperCase() : "DEPOSIT_COLLECTED";
        if (!"DEPOSIT_COLLECTED".equals(entryType) && !"ADVANCE_TOPUP".equals(entryType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid deposit collection entryType: " + entryType);
        }
        BigDecimal current = getDepositBalance(member.getId());
        BigDecimal nextBal = current.add(req.amount());

        LibMemberDepositLedger entry = new LibMemberDepositLedger();
        entry.setEntryNo(sequenceService.nextFormatted("LIB_DEP_" + Year.now().getValue(), "DEP-" + Year.now().getValue() + "-", 6));
        entry.setReceiptNo(sequenceService.nextFormatted("LIB_DRCP_" + Year.now().getValue(), "DRCP-" + Year.now().getValue() + "-", 6));
        entry.setMember(member);
        entry.setEntryType(entryType);
        entry.setAmount(req.amount());
        entry.setBalanceAfter(nextBal);
        entry.setPaymentMode(normalizeMode(req.paymentMode(), "CASH"));
        entry.setReferenceNo(trimToNull(req.referenceNo()));
        entry.setRemarks(trimToNull(req.remarks()));
        entry.setCreatedBy(SecurityUtils.getCurrentUsername());
        return toDepositView(depositRepository.save(entry));
    }

    @Transactional
    public DepositLedgerView deductDepositForFine(LibFine fine, BigDecimal amount) {
        LibMember member = fine.getMember();
        BigDecimal current = getDepositBalance(member.getId());
        if (current.compareTo(amount) < 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Insufficient caution deposit / advance balance (Available: Rs. " + current + ", Required: Rs. " + amount + ")"
            );
        }
        BigDecimal nextBal = current.subtract(amount);
        LibMemberDepositLedger entry = new LibMemberDepositLedger();
        entry.setEntryNo(sequenceService.nextFormatted("LIB_DEP_" + Year.now().getValue(), "DEP-" + Year.now().getValue() + "-", 6));
        entry.setReceiptNo(fine.getReceiptNo());
        entry.setMember(member);
        entry.setEntryType("FINE_DEDUCTED");
        entry.setAmount(amount);
        entry.setBalanceAfter(nextBal);
        entry.setPaymentMode("ADJUSTMENT");
        entry.setFine(fine);
        entry.setRemarks("Adjusted against fine " + fine.getFineNo());
        entry.setCreatedBy(SecurityUtils.getCurrentUsername());
        return toDepositView(depositRepository.save(entry));
    }

    @Transactional
    public DepositLedgerView refundAllDeposit(DepositRefundRequest req) {
        LibMember member = memberRepository.findByMemberCodeOrBarcode(req.memberCodeOrBarcode().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        long activeLoans = txnRepository.countByMemberIdAndStatus(member.getId(), "ISSUED");
        if (activeLoans > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot refund deposit while " + activeLoans + " book(s) are still issued");
        }
        BigDecimal unpaidFines = fineRepository.sumUnpaidByMemberId(member.getId());
        if (unpaidFines != null && unpaidFines.compareTo(BigDecimal.ZERO) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Settle or deduct unpaid fines (Rs. " + unpaidFines + ") before refunding deposit");
        }
        BigDecimal current = getDepositBalance(member.getId());
        if (current.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member has zero deposit balance to refund");
        }
        LibMemberDepositLedger entry = new LibMemberDepositLedger();
        entry.setEntryNo(sequenceService.nextFormatted("LIB_DEP_" + Year.now().getValue(), "DEP-" + Year.now().getValue() + "-", 6));
        entry.setReceiptNo(sequenceService.nextFormatted("LIB_DRCP_" + Year.now().getValue(), "DRCP-" + Year.now().getValue() + "-", 6));
        entry.setMember(member);
        entry.setEntryType("DEPOSIT_REFUNDED");
        entry.setAmount(current);
        entry.setBalanceAfter(BigDecimal.ZERO);
        entry.setPaymentMode(normalizeMode(req.paymentMode(), "CASH"));
        entry.setReferenceNo(trimToNull(req.referenceNo()));
        entry.setRemarks(trimToNull(req.remarks()) != null ? req.remarks().trim() : "Caution Deposit Refund");
        entry.setCreatedBy(SecurityUtils.getCurrentUsername());
        return toDepositView(depositRepository.save(entry));
    }

    @Transactional
    public SubscriptionView collectSubscription(SubscriptionCollectRequest req) {
        LibMember member = memberRepository.findByMemberCodeOrBarcode(req.memberCodeOrBarcode().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found: " + req.memberCodeOrBarcode()));
        LibFeePlan plan = planRepository.findById(req.planId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fee plan not found"));
        if (!"SUBSCRIPTION".equals(plan.getFeeType()) && !"BOOK_BANK".equals(plan.getFeeType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected plan is not a subscription/membership plan");
        }

        LocalDate today = LocalDate.now();
        List<LibMemberSubscription> activeSubs = subscriptionRepository.findActiveValidOn(member.getId(), today);
        LocalDate validFrom = req.validFrom() != null
            ? req.validFrom()
            : (!activeSubs.isEmpty() ? activeSubs.get(0).getValidTo().plusDays(1) : today);
        int days = plan.getDurationDays() != null && plan.getDurationDays() > 0 ? plan.getDurationDays() : 365;
        LocalDate validTo = req.validTo() != null ? req.validTo() : validFrom.plusDays(days - 1L);
        if (validTo.isBefore(validFrom)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "validTo cannot be before validFrom");
        }

        BigDecimal amt = req.amountPaid() != null ? req.amountPaid() : plan.getAmount();
        LibMemberSubscription sub = new LibMemberSubscription();
        sub.setReceiptNo(sequenceService.nextFormatted("LIB_SRCP_" + Year.now().getValue(), "SRCP-" + Year.now().getValue() + "-", 6));
        sub.setMember(member);
        sub.setPlan(plan);
        sub.setValidFrom(validFrom);
        sub.setValidTo(validTo);
        sub.setAmountPaid(amt);
        sub.setPaymentMode(normalizeMode(req.paymentMode(), "CASH"));
        sub.setReferenceNo(trimToNull(req.referenceNo()));
        sub.setStatus("ACTIVE");
        sub.setCollectedBy(SecurityUtils.getCurrentUsername());
        sub.setCollectedAt(LocalDateTime.now());
        return toSubscriptionView(subscriptionRepository.save(sub));
    }

    @Transactional(readOnly = true)
    public MemberFinancialSummaryView getMemberFinancialSummary(Long memberId) {
        LibMember member = memberRepository.findById(memberId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        BigDecimal bal = getDepositBalance(memberId);
        SubscriptionStatusInfo subInfo = getSubscriptionStatusInfo(memberId, member.getCategory().getCode());
        List<DepositLedgerView> ledger = depositRepository.findByMemberIdOrderByCreatedAtDescIdDesc(memberId)
            .stream().map(this::toDepositView).toList();
        List<SubscriptionView> subs = subscriptionRepository.findByMemberIdOrderByValidToDescIdDesc(memberId)
            .stream().map(this::toSubscriptionView).toList();
        return new MemberFinancialSummaryView(bal, subInfo.status(), subInfo.validTo(), ledger, subs);
    }

    @Transactional(readOnly = true)
    public PageResponse<DepositLedgerView> listDeposits(int page, int size) {
        return PageResponse.from(
            depositRepository.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)))),
            this::toDepositView
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<SubscriptionView> listSubscriptions(int page, int size) {
        return PageResponse.from(
            subscriptionRepository.findAllByOrderByCollectedAtDescIdDesc(PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)))),
            this::toSubscriptionView
        );
    }

    @Transactional(readOnly = true)
    public FeeCollectionSummaryView getCollectionSummary() {
        BigDecimal collected = nonNull(depositRepository.sumTotalCollected());
        BigDecimal refunded = nonNull(depositRepository.sumTotalRefunded());
        BigDecimal subs = nonNull(subscriptionRepository.sumTotalCollected());
        BigDecimal finesPaid = nonNull(fineRepository.sumTotalCollected());
        BigDecimal finesUnpaid = nonNull(fineRepository.sumTotalUnpaid());
        BigDecimal netHeld = collected.subtract(refunded).max(BigDecimal.ZERO);
        return new FeeCollectionSummaryView(collected, refunded, netHeld, subs, finesPaid, finesUnpaid);
    }

    public FeePlanView toPlanView(LibFeePlan p) {
        return new FeePlanView(
            p.getId(), p.getCode(), p.getName(), p.getFeeType(), p.getCategoryCode(),
            p.getAmount(), p.getDurationDays(), p.isRefundable(), p.isBlocksCirculation(), p.isActive()
        );
    }

    public DepositLedgerView toDepositView(LibMemberDepositLedger l) {
        return new DepositLedgerView(
            l.getId(), l.getEntryNo(), l.getMember().getId(), l.getMember().getMemberCode(),
            l.getMember().getFullName(), l.getEntryType(), l.getAmount(), l.getBalanceAfter(),
            l.getPaymentMode(), l.getReferenceNo(), l.getReceiptNo(), l.getRemarks(),
            l.getCreatedBy(), l.getCreatedAt()
        );
    }

    public SubscriptionView toSubscriptionView(LibMemberSubscription s) {
        return new SubscriptionView(
            s.getId(), s.getReceiptNo(), s.getMember().getId(), s.getMember().getMemberCode(),
            s.getMember().getFullName(), s.getPlan().getId(), s.getPlan().getCode(), s.getPlan().getName(),
            s.getValidFrom(), s.getValidTo(), s.getAmountPaid(), s.getPaymentMode(), s.getReferenceNo(),
            s.getStatus(), s.getCollectedBy(), s.getCollectedAt()
        );
    }

    public record SubscriptionStatusInfo(String status, LocalDate validTo, boolean mandatory) {}

    private static BigDecimal nonNull(BigDecimal val) {
        return val != null ? val : BigDecimal.ZERO;
    }

    private static String normalizeMode(String mode, String def) {
        return mode != null && !mode.isBlank() ? mode.trim().toUpperCase() : def;
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
