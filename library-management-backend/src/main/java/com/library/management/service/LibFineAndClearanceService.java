package com.library.management.service;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.LibClearanceCertificate;
import com.library.management.entity.LibFine;
import com.library.management.entity.LibMember;
import com.library.management.repository.*;
import com.library.management.security.SecurityUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;

@Service
public class LibFineAndClearanceService {
    private final LibFineRepository fineRepository;
    private final LibMemberRepository memberRepository;
    private final LibCirculationTxnRepository txnRepository;
    private final LibClearanceCertificateRepository clearanceRepository;
    private final LibCirculationService circulationService;
    private final LibFeeService feeService;
    private final LibSequenceService sequenceService;

    public LibFineAndClearanceService(
        LibFineRepository fineRepository,
        LibMemberRepository memberRepository,
        LibCirculationTxnRepository txnRepository,
        LibClearanceCertificateRepository clearanceRepository,
        LibCirculationService circulationService,
        LibFeeService feeService,
        LibSequenceService sequenceService
    ) {
        this.fineRepository = fineRepository;
        this.memberRepository = memberRepository;
        this.txnRepository = txnRepository;
        this.clearanceRepository = clearanceRepository;
        this.circulationService = circulationService;
        this.feeService = feeService;
        this.sequenceService = sequenceService;
    }

    @Transactional(readOnly = true)
    public PageResponse<FineView> searchFines(String q, String status, int page, int size) {
        PageRequest pageable = PageRequest.of(
            Math.max(0, page),
            Math.max(1, Math.min(size, 100)),
            Sort.by(Sort.Direction.DESC, "createdAt")
        );
        String st = status != null && !status.isBlank() ? status.trim().toUpperCase() : null;
        Page<LibFine> result = fineRepository.search(q != null && !q.isBlank() ? q.trim() : null, st, pageable);
        return PageResponse.from(result, LibFineAndClearanceService::toFineView);
    }

    @Transactional(readOnly = true)
    public List<FineView> getMyFines() {
        LibMember me = circulationService.getCurrentStudentMember();
        return fineRepository.findByMemberIdOrderByCreatedAtDesc(me.getId())
            .stream().map(LibFineAndClearanceService::toFineView).toList();
    }

    @Transactional
    public FineView payFine(Long fineId, FinePayRequest req) {
        LibFine fine = fineRepository.findById(fineId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fine record not found"));
        BigDecimal balance = fine.getAssessedAmount().subtract(fine.getPaidAmount()).subtract(fine.getWaivedAmount());
        if (balance.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fine is already settled");
        }
        if (req.amount().compareTo(BigDecimal.ZERO) <= 0 || req.amount().compareTo(balance) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment amount must be between 0.01 and " + balance);
        }

        String mode = req.paymentMode() != null && !req.paymentMode().isBlank()
            ? req.paymentMode().trim().toUpperCase() : "CASH";
        if (fine.getReceiptNo() == null) {
            fine.setReceiptNo(sequenceService.nextFormatted("LIB_RCPT_" + Year.now().getValue(), "LRCP-" + Year.now().getValue() + "-", 6));
        }
        if ("DEPOSIT_ADJUSTMENT".equals(mode)) {
            feeService.deductDepositForFine(fine, req.amount());
        }

        fine.setPaidAmount(fine.getPaidAmount().add(req.amount()));
        fine.setPaymentMode(mode);
        BigDecimal newBalance = fine.getAssessedAmount().subtract(fine.getPaidAmount()).subtract(fine.getWaivedAmount());
        if (newBalance.compareTo(BigDecimal.ZERO) <= 0) {
            fine.setStatus("PAID");
            fine.setSettledAt(LocalDateTime.now());
            fine.setSettledBy(SecurityUtils.getCurrentUsername());
        } else {
            fine.setStatus("PARTIAL");
        }
        return toFineView(fineRepository.save(fine));
    }

    @Transactional
    public List<FineView> settleAllUnpaidFinesFromDeposit(String memberCodeOrBarcode) {
        LibMember member = memberRepository.findByMemberCodeOrBarcode(memberCodeOrBarcode.trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        List<LibFine> unpaid = fineRepository.findByMemberIdOrderByCreatedAtDesc(member.getId()).stream()
            .filter(f -> "UNPAID".equals(f.getStatus()) || "PARTIAL".equals(f.getStatus()))
            .toList();
        if (unpaid.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No unpaid fines found for member");
        }
        return unpaid.stream().map(f -> {
            BigDecimal bal = f.getAssessedAmount().subtract(f.getPaidAmount()).subtract(f.getWaivedAmount());
            return payFine(f.getId(), new FinePayRequest(bal, "DEPOSIT_ADJUSTMENT"));
        }).toList();
    }

    @Transactional
    public FineView waiveFine(Long fineId, FineWaiveRequest req) {
        LibFine fine = fineRepository.findById(fineId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fine record not found"));
        BigDecimal balance = fine.getAssessedAmount().subtract(fine.getPaidAmount()).subtract(fine.getWaivedAmount());
        if (balance.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fine is already settled");
        }
        BigDecimal waiveAmt = req.amount() != null ? req.amount() : balance;
        if (waiveAmt.compareTo(BigDecimal.ZERO) <= 0 || waiveAmt.compareTo(balance) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Waive amount must be between 0.01 and " + balance);
        }

        fine.setWaivedAmount(fine.getWaivedAmount().add(waiveAmt));
        fine.setWaiveReason(req.reason().trim());
        fine.setWaivedBy(SecurityUtils.getCurrentUsername());
        BigDecimal newBalance = fine.getAssessedAmount().subtract(fine.getPaidAmount()).subtract(fine.getWaivedAmount());
        if (newBalance.compareTo(BigDecimal.ZERO) <= 0) {
            fine.setStatus(fine.getPaidAmount().compareTo(BigDecimal.ZERO) > 0 ? "PAID" : "WAIVED");
            fine.setSettledAt(LocalDateTime.now());
            fine.setSettledBy(SecurityUtils.getCurrentUsername());
        } else {
            fine.setStatus("PARTIAL");
        }
        return toFineView(fineRepository.save(fine));
    }

    @Transactional(readOnly = true)
    public ClearanceCheckView checkClearance(String memberCodeOrBarcode) {
        LibMember member = memberRepository.findByMemberCodeOrBarcode(memberCodeOrBarcode.trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        List<CirculationTxnView> activeLoans = circulationService.getActiveLoansForMember(member.getId());
        List<FineView> unpaidFines = fineRepository.findByMemberIdOrderByCreatedAtDesc(member.getId()).stream()
            .filter(f -> "UNPAID".equals(f.getStatus()) || "PARTIAL".equals(f.getStatus()))
            .map(LibFineAndClearanceService::toFineView)
            .toList();
        BigDecimal unpaidTotal = unpaidFines.stream()
            .map(FineView::balanceAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal depositBalance = feeService.getDepositBalance(member.getId());
        LibFeeService.SubscriptionStatusInfo subInfo = feeService.getSubscriptionStatusInfo(
            member.getId(), member.getCategory().getCode()
        );
        List<ClearanceCertificateView> certs = clearanceRepository.findByMemberIdOrderByIssuedAtDesc(member.getId())
            .stream().map(LibFineAndClearanceService::toCertView).toList();

        return new ClearanceCheckView(
            member.getId(),
            member.getMemberCode(),
            member.getFullName(),
            member.getDepartment(),
            member.getBatchYear(),
            activeLoans.isEmpty() && unpaidTotal.compareTo(BigDecimal.ZERO) == 0,
            activeLoans.size(),
            unpaidTotal,
            depositBalance,
            subInfo.status(),
            subInfo.validTo(),
            activeLoans,
            unpaidFines,
            certs
        );
    }

    @Transactional
    public ClearanceCertificateView issueClearanceCertificate(String memberCodeOrBarcode, ClearanceIssueRequest req) {
        ClearanceCheckView check = checkClearance(memberCodeOrBarcode);
        if (!check.eligible()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Member is not eligible for No-Dues: " + check.activeLoansCount() + " active books, Rs. " + check.unpaidFinesTotal() + " unpaid fines"
            );
        }
        LibMember member = memberRepository.findById(check.memberId()).orElseThrow();
        BigDecimal refundedAmount = BigDecimal.ZERO;
        if (req != null && req.refundDeposit() && check.depositBalance().compareTo(BigDecimal.ZERO) > 0) {
            DepositLedgerView refund = feeService.refundAllDeposit(new DepositRefundRequest(
                member.getMemberCode(),
                req.refundMode(),
                null,
                "Refunded on No-Dues Clearance"
            ));
            refundedAmount = refund.amount();
        }
        LibClearanceCertificate cert = new LibClearanceCertificate();
        cert.setCertificateNo(sequenceService.nextFormatted("LIB_ND_" + Year.now().getValue(), "ND-" + Year.now().getValue() + "-", 5));
        cert.setMember(member);
        cert.setIssuedBy(SecurityUtils.getCurrentUsername());
        cert.setRefundedDepositAmount(refundedAmount);
        cert.setRemarks(req != null && req.remarks() != null && !req.remarks().isBlank() ? req.remarks().trim() : "No Library Dues");
        return toCertView(clearanceRepository.save(cert));
    }

    public static FineView toFineView(LibFine f) {
        BigDecimal balance = f.getAssessedAmount().subtract(f.getPaidAmount()).subtract(f.getWaivedAmount());
        if (balance.compareTo(BigDecimal.ZERO) < 0) balance = BigDecimal.ZERO;
        return new FineView(
            f.getId(),
            f.getFineNo(),
            f.getTxn().getId(),
            f.getTxn().getTxnNo(),
            f.getTxn().getCopy().getTitle().getTitle(),
            f.getTxn().getCopy().getAccessionNo(),
            f.getMember().getId(),
            f.getMember().getMemberCode(),
            f.getMember().getFullName(),
            f.getFineType(),
            f.getAssessedAmount(),
            f.getPaidAmount(),
            f.getWaivedAmount(),
            balance,
            f.getWaiveReason(),
            f.getStatus(),
            f.getReceiptNo(),
            f.getPaymentMode(),
            f.getSettledAt(),
            f.getCreatedAt()
        );
    }

    public static ClearanceCertificateView toCertView(LibClearanceCertificate c) {
        return new ClearanceCertificateView(
            c.getId(),
            c.getCertificateNo(),
            c.getMember().getId(),
            c.getMember().getMemberCode(),
            c.getMember().getFullName(),
            c.getIssuedAt(),
            c.getIssuedBy(),
            c.getRefundedDepositAmount(),
            c.getRemarks()
        );
    }
}
