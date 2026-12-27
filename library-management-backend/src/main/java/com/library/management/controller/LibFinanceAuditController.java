package com.library.management.controller;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.service.LibFineAndClearanceService;
import com.library.management.service.LibOperationsService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class LibFinanceAuditController {
    private final LibFineAndClearanceService fineService;
    private final LibOperationsService opsService;

    public LibFinanceAuditController(
        LibFineAndClearanceService fineService,
        LibOperationsService opsService
    ) {
        this.fineService = fineService;
        this.opsService = opsService;
    }

    @GetMapping("/api/library/dashboard")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_REPORTS')")
    public DashboardSummaryView dashboard() {
        return opsService.getDashboardSummary();
    }

    @GetMapping("/api/library/fines")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_REPORTS')")
    public PageResponse<FineView> listFines(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return fineService.searchFines(q, status, page, size);
    }

    @PostMapping("/api/library/fines/{fineId}/pay")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public FineView payFine(@PathVariable Long fineId, @Valid @RequestBody FinePayRequest request) {
        return fineService.payFine(fineId, request);
    }

    @PostMapping("/api/library/fines/{fineId}/waive")
    @PreAuthorize("hasAuthority('LIBRARY_FINE_WAIVE')")
    public FineView waiveFine(@PathVariable Long fineId, @Valid @RequestBody FineWaiveRequest request) {
        return fineService.waiveFine(fineId, request);
    }

    @GetMapping("/api/library/clearance/check")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION')")
    public ClearanceCheckView checkClearance(@RequestParam String code) {
        return fineService.checkClearance(code);
    }

    @PostMapping("/api/library/clearance/issue")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public ClearanceCertificateView issueClearance(
        @RequestParam String code,
        @RequestBody(required = false) ClearanceIssueRequest request
    ) {
        return fineService.issueClearanceCertificate(code, request);
    }

    @GetMapping("/api/library/audits")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public List<StockAuditView> listAudits() {
        return opsService.listStockAudits();
    }

    @PostMapping("/api/library/audits")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public StockAuditView startAudit(@Valid @RequestBody StockAuditCreateRequest request) {
        return opsService.startStockAudit(request);
    }

    @GetMapping("/api/library/audits/{auditId}")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public StockAuditDetailView auditDetail(@PathVariable Long auditId) {
        return opsService.getAuditDetail(auditId);
    }

    @PostMapping("/api/library/audits/{auditId}/scan")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public StockAuditDetailView scanAudit(@PathVariable Long auditId, @Valid @RequestBody StockAuditScanRequest request) {
        return opsService.scanAuditCopy(auditId, request);
    }

    @PostMapping("/api/library/audits/{auditId}/close")
    @PreAuthorize("hasAuthority('LIBRARY_CATALOG_MANAGE')")
    public StockAuditDetailView closeAudit(@PathVariable Long auditId) {
        return opsService.closeStockAudit(auditId);
    }

    @PostMapping("/api/library/gate/scan")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION')")
    public GateLogView scanGate(@Valid @RequestBody GateScanRequest request) {
        return opsService.scanReadingRoomGate(request);
    }

    @GetMapping("/api/library/gate/logs")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_REPORTS')")
    public PageResponse<GateLogView> gateLogs(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return opsService.listGateLogs(page, size);
    }
}
