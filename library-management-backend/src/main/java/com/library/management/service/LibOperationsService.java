package com.library.management.service;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.*;
import com.library.management.repository.*;
import com.library.management.security.SecurityUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class LibOperationsService {
    private final LibBookTitleRepository titleRepository;
    private final LibBookCopyRepository copyRepository;
    private final LibMemberRepository memberRepository;
    private final LibUserRepository userRepository;
    private final LibCirculationTxnRepository txnRepository;
    private final LibReservationRepository reservationRepository;
    private final LibFineRepository fineRepository;
    private final LibStockAuditRepository auditRepository;
    private final LibStockAuditScanRepository auditScanRepository;
    private final LibGateLogRepository gateLogRepository;
    private final LibCatalogService catalogService;
    private final LibFeeService feeService;

    public LibOperationsService(
        LibBookTitleRepository titleRepository,
        LibBookCopyRepository copyRepository,
        LibMemberRepository memberRepository,
        LibUserRepository userRepository,
        LibCirculationTxnRepository txnRepository,
        LibReservationRepository reservationRepository,
        LibFineRepository fineRepository,
        LibStockAuditRepository auditRepository,
        LibStockAuditScanRepository auditScanRepository,
        LibGateLogRepository gateLogRepository,
        LibCatalogService catalogService,
        LibFeeService feeService
    ) {
        this.titleRepository = titleRepository;
        this.copyRepository = copyRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.txnRepository = txnRepository;
        this.reservationRepository = reservationRepository;
        this.fineRepository = fineRepository;
        this.auditRepository = auditRepository;
        this.auditScanRepository = auditScanRepository;
        this.gateLogRepository = gateLogRepository;
        this.catalogService = catalogService;
        this.feeService = feeService;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryView getDashboardSummary() {
        long totalTitles = titleRepository.count();
        long totalCopies = copyRepository.count();
        long availableCopies = copyRepository.countByStatus("AVAILABLE");
        long issuedCopies = copyRepository.countByStatus("ISSUED");
        long activeMembers = memberRepository.countByStatus("ACTIVE");
        long studentLogins = userRepository.search(null, "STUDENT", true, PageRequest.of(0, 1)).getTotalElements();
        long activeLoans = txnRepository.countByStatus("ISSUED");
        long overdueLoans = txnRepository.countByStatusAndDueDateBefore("ISSUED", LocalDate.now());
        long activeReservations = reservationRepository.countByStatusIn(List.of("QUEUED", "READY"));
        long readingRoomInside = gateLogRepository.countByExitAtIsNull();
        BigDecimal totalUnpaid = fineRepository.sumTotalUnpaid();
        BigDecimal totalCollected = fineRepository.sumTotalCollected();
        FeeCollectionSummaryView feeSummary = feeService.getCollectionSummary();

        return new DashboardSummaryView(
            totalTitles, totalCopies, availableCopies, issuedCopies,
            activeMembers, studentLogins, activeLoans, overdueLoans,
            activeReservations, readingRoomInside,
            totalUnpaid != null ? totalUnpaid : BigDecimal.ZERO,
            totalCollected != null ? totalCollected : BigDecimal.ZERO,
            feeSummary.netDepositsHeld(),
            feeSummary.totalSubscriptionsCollected()
        );
    }

    @Transactional
    public StockAuditView startStockAudit(StockAuditCreateRequest req) {
        LibStockAudit audit = new LibStockAudit();
        audit.setAuditName(req.auditName().trim());
        audit.setStartedBy(SecurityUtils.getCurrentUsername());
        audit.setTotalExpected((int) copyRepository.countByStatus("AVAILABLE"));
        return toAuditView(auditRepository.save(audit));
    }

    @Transactional(readOnly = true)
    public List<StockAuditView> listStockAudits() {
        return auditRepository.findAllByOrderByStartedAtDesc().stream().map(this::toAuditView).toList();
    }

    @Transactional
    public StockAuditDetailView scanAuditCopy(Long auditId, StockAuditScanRequest req) {
        LibStockAudit audit = auditRepository.findById(auditId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock audit not found"));
        if (!"OPEN".equals(audit.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock audit is already CLOSED");
        }
        String code = req.copyBarcodeOrAccession().trim();
        LibBookCopy copy = copyRepository.findByBarcodeIgnoreCase(code)
            .or(() -> copyRepository.findByAccessionNoIgnoreCase(code))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book copy not found: " + code));

        if (!auditScanRepository.existsByAuditIdAndCopyId(auditId, copy.getId())) {
            LibStockAuditScan scan = new LibStockAuditScan();
            scan.setAudit(audit);
            scan.setCopy(copy);
            scan.setScannedBy(SecurityUtils.getCurrentUsername());
            auditScanRepository.save(scan);
        }
        audit.setTotalFound((int) auditScanRepository.countByAuditId(auditId));
        auditRepository.save(audit);
        return getAuditDetail(auditId);
    }

    @Transactional
    public StockAuditDetailView closeStockAudit(Long auditId) {
        LibStockAudit audit = auditRepository.findById(auditId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock audit not found"));
        StockAuditDetailView detail = getAuditDetail(auditId);
        audit.setStatus("CLOSED");
        audit.setClosedAt(LocalDateTime.now());
        audit.setTotalFound(detail.scannedCopies().size());
        audit.setTotalMissing(detail.missingCopies().size());
        auditRepository.save(audit);
        return getAuditDetail(auditId);
    }

    @Transactional(readOnly = true)
    public StockAuditDetailView getAuditDetail(Long auditId) {
        LibStockAudit audit = auditRepository.findById(auditId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock audit not found"));
        List<LibStockAuditScan> scans = auditScanRepository.findByAuditIdOrderByScannedAtDesc(auditId);
        Set<Long> scannedIds = scans.stream().map(s -> s.getCopy().getId()).collect(Collectors.toSet());
        List<CopyView> scanned = scans.stream().map(s -> catalogService.toCopyView(s.getCopy())).toList();
        List<CopyView> missing = copyRepository.findByStatus("AVAILABLE").stream()
            .filter(c -> !scannedIds.contains(c.getId()))
            .map(catalogService::toCopyView)
            .toList();
        return new StockAuditDetailView(toAuditView(audit), scanned, missing);
    }

    @Transactional
    public GateLogView scanReadingRoomGate(GateScanRequest req) {
        LibMember member = memberRepository.findByMemberCodeOrBarcode(req.memberCodeOrBarcode().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found: " + req.memberCodeOrBarcode()));
        LibGateLog open = gateLogRepository.findFirstByMemberIdAndExitAtIsNullOrderByEntryAtDesc(member.getId()).orElse(null);
        if (open != null) {
            open.setExitAt(LocalDateTime.now());
            return toGateView(gateLogRepository.save(open));
        }
        LibGateLog entry = new LibGateLog();
        entry.setMember(member);
        entry.setDeviceLabel(req.deviceLabel() != null && !req.deviceLabel().isBlank() ? req.deviceLabel().trim() : "Main Reading Room");
        return toGateView(gateLogRepository.save(entry));
    }

    @Transactional(readOnly = true)
    public PageResponse<GateLogView> listGateLogs(int page, int size) {
        return PageResponse.from(
            gateLogRepository.findAllByOrderByEntryAtDesc(PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)))),
            this::toGateView
        );
    }

    private StockAuditView toAuditView(LibStockAudit a) {
        return new StockAuditView(
            a.getId(), a.getAuditName(), a.getStartedAt(), a.getClosedAt(),
            a.getStartedBy(), a.getStatus(), a.getTotalExpected(), a.getTotalFound(), a.getTotalMissing()
        );
    }

    private GateLogView toGateView(LibGateLog g) {
        return new GateLogView(
            g.getId(), g.getMember().getId(), g.getMember().getMemberCode(),
            g.getMember().getFullName(), g.getMember().getDepartment(),
            g.getEntryAt(), g.getExitAt(), g.getDeviceLabel()
        );
    }
}
