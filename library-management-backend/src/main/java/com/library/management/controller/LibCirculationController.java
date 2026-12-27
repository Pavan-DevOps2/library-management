package com.library.management.controller;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.LibMember;
import com.library.management.service.LibCirculationService;
import com.library.management.service.LibFineAndClearanceService;
import com.library.management.service.LibMemberService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class LibCirculationController {
    private final LibCirculationService circulationService;
    private final LibFineAndClearanceService fineService;
    private final LibMemberService memberService;

    public LibCirculationController(
        LibCirculationService circulationService,
        LibFineAndClearanceService fineService,
        LibMemberService memberService
    ) {
        this.circulationService = circulationService;
        this.fineService = fineService;
        this.memberService = memberService;
    }

    @PostMapping("/api/library/circulation/issue")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public CirculationTxnView issueBook(@Valid @RequestBody IssueBookRequest request) {
        return circulationService.issueBook(request);
    }

    @PostMapping("/api/library/circulation/return")
    @PreAuthorize("hasAuthority('LIBRARY_CIRCULATION')")
    public ReturnResultView returnBook(@Valid @RequestBody ReturnBookRequest request) {
        return circulationService.returnBook(request);
    }

    @PostMapping("/api/library/circulation/renew")
    @PreAuthorize("hasAnyAuthority('LIBRARY_CIRCULATION', 'LIBRARY_STUDENT_SELF')")
    public CirculationTxnView renewBook(@Valid @RequestBody RenewBookRequest request) {
        return circulationService.renewBook(request.txnId());
    }

    @GetMapping("/api/library/circulation/transactions")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_REPORTS')")
    public PageResponse<CirculationTxnView> searchTransactions(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "false") boolean overdueOnly,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return circulationService.searchTransactions(q, status, overdueOnly, page, size);
    }

    @GetMapping("/api/library/circulation/member/{memberId}/active")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION')")
    public List<CirculationTxnView> memberActiveLoans(@PathVariable Long memberId) {
        return circulationService.getActiveLoansForMember(memberId);
    }

    @GetMapping("/api/library/reservations")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION')")
    public PageResponse<ReservationView> listReservations(
        @RequestParam(defaultValue = "QUEUED") String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return circulationService.listReservations(status, page, size);
    }

    @PostMapping("/api/library/reservations")
    @PreAuthorize("hasAnyAuthority('LIBRARY_CIRCULATION', 'LIBRARY_STUDENT_SELF')")
    public ReservationView placeReservation(@Valid @RequestBody ReserveBookRequest request) {
        return circulationService.placeReservation(request);
    }

    @PostMapping("/api/library/reservations/{id}/cancel")
    @PreAuthorize("hasAnyAuthority('LIBRARY_CIRCULATION', 'LIBRARY_STUDENT_SELF')")
    public ReservationView cancelReservation(@PathVariable Long id) {
        return circulationService.cancelReservation(id);
    }

    // --- Student Self-Service Portal Endpoints ---
    @GetMapping("/api/library/student/profile")
    @PreAuthorize("hasAuthority('LIBRARY_STUDENT_SELF')")
    public MemberView studentProfile() {
        LibMember me = circulationService.getCurrentStudentMember();
        return memberService.toMemberView(me);
    }

    @GetMapping("/api/library/student/loans")
    @PreAuthorize("hasAuthority('LIBRARY_STUDENT_SELF')")
    public PageResponse<CirculationTxnView> myLoans(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return circulationService.getMyTransactions(page, size);
    }

    @GetMapping("/api/library/student/reservations")
    @PreAuthorize("hasAuthority('LIBRARY_STUDENT_SELF')")
    public List<ReservationView> myReservations() {
        return circulationService.getMyReservations();
    }

    @GetMapping("/api/library/student/fines")
    @PreAuthorize("hasAuthority('LIBRARY_STUDENT_SELF')")
    public List<FineView> myFines() {
        return fineService.getMyFines();
    }
}
