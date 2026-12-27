package com.library.management.service;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.*;
import com.library.management.repository.*;
import com.library.management.security.AuthenticatedLibraryPrincipal;
import com.library.management.security.SecurityUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class LibCirculationService {
    private static final BigDecimal FINE_BLOCK_THRESHOLD = new BigDecimal("100.00");
    private static final int HOLD_HOURS = 48;

    private final LibBookCopyRepository copyRepository;
    private final LibBookTitleRepository titleRepository;
    private final LibMemberRepository memberRepository;
    private final LibCirculationTxnRepository txnRepository;
    private final LibReservationRepository reservationRepository;
    private final LibFineRepository fineRepository;
    private final LibSequenceService sequenceService;
    private final LibFeeService feeService;

    public LibCirculationService(
        LibBookCopyRepository copyRepository,
        LibBookTitleRepository titleRepository,
        LibMemberRepository memberRepository,
        LibCirculationTxnRepository txnRepository,
        LibReservationRepository reservationRepository,
        LibFineRepository fineRepository,
        LibSequenceService sequenceService,
        LibFeeService feeService
    ) {
        this.copyRepository = copyRepository;
        this.titleRepository = titleRepository;
        this.memberRepository = memberRepository;
        this.txnRepository = txnRepository;
        this.reservationRepository = reservationRepository;
        this.fineRepository = fineRepository;
        this.sequenceService = sequenceService;
        this.feeService = feeService;
    }

    @Transactional
    public CirculationTxnView issueBook(IssueBookRequest req) {
        LibMember member = memberRepository.findByMemberCodeOrBarcode(req.memberCodeOrBarcode().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found: " + req.memberCodeOrBarcode()));
        if (!"ACTIVE".equals(member.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member status is " + member.getStatus() + "; cannot issue books");
        }
        feeService.enforceActiveSubscriptionIfRequired(member);

        LibBookCopy copy = copyRepository.findByBarcodeOrAccessionForUpdate(req.copyBarcodeOrAccession().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book copy not found: " + req.copyBarcodeOrAccession()));

        if (!"LENDABLE".equals(copy.getCirculationType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This copy is REFERENCE_ONLY and cannot be checked out");
        }

        LibReservation readyHold = null;
        if ("RESERVED".equals(copy.getStatus())) {
            readyHold = reservationRepository.findFirstByTitleIdAndStatusOrderByRequestedAtAsc(copy.getTitle().getId(), "READY")
                .orElse(null);
            if (readyHold == null || !readyHold.getMember().getId().equals(member.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This copy is currently held on reservation for another member");
            }
        } else if (!"AVAILABLE".equals(copy.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Book copy is not available (status: " + copy.getStatus() + ")");
        }

        long activeLoans = txnRepository.countByMemberIdAndStatus(member.getId(), "ISSUED");
        if (activeLoans >= member.getCategory().getMaxBooks()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Borrowing limit reached (" + activeLoans + "/" + member.getCategory().getMaxBooks() + " books)"
            );
        }

        BigDecimal unpaidFines = fineRepository.sumUnpaidByMemberId(member.getId());
        if (unpaidFines != null && unpaidFines.compareTo(FINE_BLOCK_THRESHOLD) > 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Member has unpaid fines of Rs. " + unpaidFines + " (exceeds Rs. " + FINE_BLOCK_THRESHOLD + " limit)"
            );
        }

        String txnNo = sequenceService.nextFormatted("LIB_TXN_" + Year.now().getValue(), "TXN-" + Year.now().getValue() + "-", 6);
        LocalDate dueDate = LocalDate.now().plusDays(member.getCategory().getLoanDays());

        LibCirculationTxn txn = new LibCirculationTxn();
        txn.setTxnNo(txnNo);
        txn.setCopy(copy);
        txn.setMember(member);
        txn.setIssuedAt(LocalDateTime.now());
        txn.setDueDate(dueDate);
        txn.setStatus("ISSUED");
        txn.setIssuedBy(SecurityUtils.getCurrentUsername());
        txn.setRemarks(req.remarks() != null && !req.remarks().isBlank() ? req.remarks().trim() : null);
        txn = txnRepository.save(txn);

        copy.setStatus("ISSUED");
        copyRepository.save(copy);

        if (readyHold != null) {
            readyHold.setStatus("FULFILLED");
            reservationRepository.save(readyHold);
        }

        return toTxnView(txn);
    }

    @Transactional
    public ReturnResultView returnBook(ReturnBookRequest req) {
        LibBookCopy copy = copyRepository.findByBarcodeOrAccessionForUpdate(req.copyBarcodeOrAccession().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book copy not found: " + req.copyBarcodeOrAccession()));

        LibCirculationTxn txn = txnRepository.findByCopyIdAndStatus(copy.getId(), "ISSUED")
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No active loan found for copy " + copy.getAccessionNo()));

        LocalDateTime now = LocalDateTime.now();
        txn.setReturnedAt(now);
        txn.setReturnedTo(SecurityUtils.getCurrentUsername());
        txn.setStatus("RETURNED");
        if (req.remarks() != null && !req.remarks().isBlank()) {
            txn.setRemarks(req.remarks().trim());
        }
        txn = txnRepository.save(txn);

        if (req.conditionStatus() != null && !req.conditionStatus().isBlank()) {
            copy.setConditionStatus(req.conditionStatus().trim().toUpperCase());
        }

        FineView fineView = null;
        BigDecimal overdueFine = computeEstimatedFine(txn, LocalDate.now());
        if (overdueFine.compareTo(BigDecimal.ZERO) > 0) {
            fineView = createFine(txn, "OVERDUE", overdueFine);
        }
        if (req.damageFineAmount() != null && req.damageFineAmount().compareTo(BigDecimal.ZERO) > 0) {
            fineView = createFine(txn, "DAMAGE", req.damageFineAmount());
        }

        String allocatedMember = null;
        if ("LOST".equals(copy.getConditionStatus()) || "DAMAGED".equals(copy.getConditionStatus())) {
            copy.setStatus("LOST".equals(copy.getConditionStatus()) ? "LOST" : "AVAILABLE");
        } else {
            LibReservation nextQueued = reservationRepository
                .findFirstByTitleIdAndStatusOrderByRequestedAtAsc(copy.getTitle().getId(), "QUEUED")
                .orElse(null);
            if (nextQueued != null) {
                nextQueued.setStatus("READY");
                nextQueued.setAllocatedCopy(copy);
                nextQueued.setHoldExpiresAt(now.plusHours(HOLD_HOURS));
                reservationRepository.save(nextQueued);
                copy.setStatus("RESERVED");
                allocatedMember = nextQueued.getMember().getMemberCode() + " - " + nextQueued.getMember().getFullName();
            } else {
                copy.setStatus("AVAILABLE");
            }
        }
        copyRepository.save(copy);

        return new ReturnResultView(toTxnView(txn), fineView, allocatedMember);
    }

    @Transactional
    public CirculationTxnView renewBook(Long txnId) {
        LibCirculationTxn txn = txnRepository.findById(txnId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Circulation transaction not found"));
        if (!"ISSUED".equals(txn.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only ISSUED books can be renewed");
        }
        enforceOwnershipIfStudent(txn.getMember());
        feeService.enforceActiveSubscriptionIfRequired(txn.getMember());

        int maxRenewals = txn.getMember().getCategory().getMaxRenewals();
        if (txn.getRenewalCount() >= maxRenewals) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Renewal limit reached (" + maxRenewals + ")");
        }
        if (reservationRepository.findFirstByTitleIdAndStatusOrderByRequestedAtAsc(txn.getCopy().getTitle().getId(), "QUEUED").isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot renew: another student has reserved this title");
        }
        if (computeEstimatedFine(txn, LocalDate.now()).compareTo(BigDecimal.ZERO) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Book is overdue; please return at desk to settle fine");
        }

        LocalDate base = txn.getDueDate().isAfter(LocalDate.now()) ? txn.getDueDate() : LocalDate.now();
        txn.setDueDate(base.plusDays(txn.getMember().getCategory().getLoanDays()));
        txn.setRenewalCount(txn.getRenewalCount() + 1);
        return toTxnView(txnRepository.save(txn));
    }

    @Transactional(readOnly = true)
    public PageResponse<CirculationTxnView> searchTransactions(String q, String status, boolean overdueOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(
            Math.max(0, page),
            Math.max(1, Math.min(size, 100)),
            Sort.by(Sort.Direction.DESC, "issuedAt")
        );
        String normStatus = status != null && !status.isBlank() ? status.trim().toUpperCase() : null;
        Page<LibCirculationTxn> result = txnRepository.search(
            trimToNull(q), normStatus, overdueOnly, LocalDate.now(), pageable
        );
        return PageResponse.from(result, this::toTxnView);
    }

    @Transactional(readOnly = true)
    public List<CirculationTxnView> getActiveLoansForMember(Long memberId) {
        return txnRepository.findByMemberIdAndStatusOrderByDueDateAsc(memberId, "ISSUED")
            .stream().map(this::toTxnView).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<CirculationTxnView> getMyTransactions(int page, int size) {
        LibMember member = getCurrentStudentMember();
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)));
        return PageResponse.from(txnRepository.findByMemberIdOrderByIssuedAtDesc(member.getId(), pageable), this::toTxnView);
    }

    @Transactional
    public ReservationView placeReservation(ReserveBookRequest req) {
        LibBookTitle title = titleRepository.findById(req.titleId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book title not found"));

        LibMember member;
        AuthenticatedLibraryPrincipal p = SecurityUtils.getCurrentPrincipal();
        if (p != null && "STUDENT".equals(p.roleCode())) {
            member = getCurrentStudentMember();
        } else {
            if (req.memberCodeOrBarcode() == null || req.memberCodeOrBarcode().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member code is required");
            }
            member = memberRepository.findByMemberCodeOrBarcode(req.memberCodeOrBarcode().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        }

        if (!"ACTIVE".equals(member.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inactive member cannot reserve books");
        }
        feeService.enforceActiveSubscriptionIfRequired(member);
        if (reservationRepository.existsByTitleIdAndMemberIdAndStatusIn(
            title.getId(), member.getId(), List.of("QUEUED", "READY")
        )) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have an active reservation for this title");
        }

        List<LibBookCopy> copies = copyRepository.findByTitleIdOrderByAccessionNoAsc(title.getId());
        boolean lendableAvailable = copies.stream()
            .anyMatch(c -> "LENDABLE".equals(c.getCirculationType()) && "AVAILABLE".equals(c.getStatus()));
        if (lendableAvailable) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lendable copy is currently AVAILABLE on the shelf — borrow directly at the desk");
        }

        LibReservation res = new LibReservation();
        res.setTitle(title);
        res.setMember(member);
        res.setStatus("QUEUED");
        return toReservationView(reservationRepository.save(res));
    }

    @Transactional(readOnly = true)
    public List<ReservationView> getMyReservations() {
        LibMember member = getCurrentStudentMember();
        return reservationRepository.findByMemberIdOrderByRequestedAtDesc(member.getId())
            .stream().map(this::toReservationView).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<ReservationView> listReservations(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
        String st = status != null && !status.isBlank() ? status.trim().toUpperCase() : "QUEUED";
        return PageResponse.from(reservationRepository.findByStatusOrderByRequestedAtAsc(st, pageable), this::toReservationView);
    }

    @Transactional
    public ReservationView cancelReservation(Long reservationId) {
        LibReservation res = reservationRepository.findById(reservationId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation not found"));
        enforceOwnershipIfStudent(res.getMember());
        if (!"QUEUED".equals(res.getStatus()) && !"READY".equals(res.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reservation is already " + res.getStatus());
        }
        if ("READY".equals(res.getStatus()) && res.getAllocatedCopy() != null) {
            releaseHoldAndPromoteNext(res.getAllocatedCopy());
        }
        res.setStatus("CANCELLED");
        return toReservationView(reservationRepository.save(res));
    }

    @Scheduled(fixedDelay = 3600_000L)
    @Transactional
    public void expireReadyHolds() {
        List<LibReservation> expired = reservationRepository.findByStatusAndHoldExpiresAtBefore("READY", LocalDateTime.now());
        for (LibReservation res : expired) {
            res.setStatus("EXPIRED");
            reservationRepository.save(res);
            if (res.getAllocatedCopy() != null) {
                releaseHoldAndPromoteNext(res.getAllocatedCopy());
            }
        }
    }

    private void releaseHoldAndPromoteNext(LibBookCopy copy) {
        LibReservation next = reservationRepository
            .findFirstByTitleIdAndStatusOrderByRequestedAtAsc(copy.getTitle().getId(), "QUEUED")
            .orElse(null);
        if (next != null) {
            next.setStatus("READY");
            next.setAllocatedCopy(copy);
            next.setHoldExpiresAt(LocalDateTime.now().plusHours(HOLD_HOURS));
            reservationRepository.save(next);
            copy.setStatus("RESERVED");
        } else {
            copy.setStatus("AVAILABLE");
        }
        copyRepository.save(copy);
    }

    private FineView createFine(LibCirculationTxn txn, String fineType, BigDecimal amount) {
        LibFine fine = new LibFine();
        fine.setFineNo(sequenceService.nextFormatted("LIB_FINE_" + Year.now().getValue(), "FINE-" + Year.now().getValue() + "-", 6));
        fine.setTxn(txn);
        fine.setMember(txn.getMember());
        fine.setFineType(fineType);
        fine.setAssessedAmount(amount);
        fine.setStatus("UNPAID");
        fine = fineRepository.save(fine);
        return LibFineAndClearanceService.toFineView(fine);
    }

    public long computeOverdueDays(LibCirculationTxn txn, LocalDate asOfDate) {
        if (txn.getDueDate() == null) return 0L;
        LocalDate end = txn.getReturnedAt() != null ? txn.getReturnedAt().toLocalDate() : asOfDate;
        long raw = ChronoUnit.DAYS.between(txn.getDueDate(), end);
        int grace = txn.getMember().getCategory().getGraceDays();
        return Math.max(0L, raw - grace);
    }

    public BigDecimal computeEstimatedFine(LibCirculationTxn txn, LocalDate asOfDate) {
        long overdueDays = computeOverdueDays(txn, asOfDate);
        if (overdueDays <= 0) return BigDecimal.ZERO;
        BigDecimal rate = txn.getMember().getCategory().getDailyFineAmount();
        if (rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO;
        BigDecimal rawFine = rate.multiply(BigDecimal.valueOf(overdueDays));
        BigDecimal cap = txn.getMember().getCategory().getMaxFineCap();
        if (cap != null && cap.compareTo(BigDecimal.ZERO) > 0 && rawFine.compareTo(cap) > 0) {
            return cap;
        }
        return rawFine;
    }

    public CirculationTxnView toTxnView(LibCirculationTxn t) {
        long overdueDays = computeOverdueDays(t, LocalDate.now());
        BigDecimal estFine = "ISSUED".equals(t.getStatus()) ? computeEstimatedFine(t, LocalDate.now()) : BigDecimal.ZERO;
        return new CirculationTxnView(
            t.getId(),
            t.getTxnNo(),
            t.getCopy().getId(),
            t.getCopy().getAccessionNo(),
            t.getCopy().getBarcode(),
            t.getCopy().getTitle().getId(),
            t.getCopy().getTitle().getTitle(),
            t.getCopy().getTitle().getAuthors(),
            t.getCopy().getRackLocation(),
            t.getMember().getId(),
            t.getMember().getMemberCode(),
            t.getMember().getFullName(),
            t.getMember().getCategory().getCode(),
            t.getIssuedAt(),
            t.getDueDate(),
            t.getReturnedAt(),
            t.getRenewalCount(),
            t.getMember().getCategory().getMaxRenewals(),
            t.getStatus(),
            overdueDays,
            estFine,
            t.getIssuedBy(),
            t.getReturnedTo(),
            t.getRemarks()
        );
    }

    public ReservationView toReservationView(LibReservation r) {
        return new ReservationView(
            r.getId(),
            r.getTitle().getId(),
            r.getTitle().getTitle(),
            r.getTitle().getAuthors(),
            r.getMember().getId(),
            r.getMember().getMemberCode(),
            r.getMember().getFullName(),
            r.getRequestedAt(),
            r.getAllocatedCopy() != null ? r.getAllocatedCopy().getAccessionNo() : null,
            r.getHoldExpiresAt(),
            r.getStatus()
        );
    }

    public LibMember getCurrentStudentMember() {
        AuthenticatedLibraryPrincipal p = SecurityUtils.getCurrentPrincipal();
        if (p == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return memberRepository.findByUserId(p.userId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No member profile linked to this login"));
    }

    private void enforceOwnershipIfStudent(LibMember owner) {
        AuthenticatedLibraryPrincipal p = SecurityUtils.getCurrentPrincipal();
        if (p != null && "STUDENT".equals(p.roleCode())) {
            LibMember me = getCurrentStudentMember();
            if (!me.getId().equals(owner.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own library records");
            }
        }
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
