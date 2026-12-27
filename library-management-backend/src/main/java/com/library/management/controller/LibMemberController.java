package com.library.management.controller;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.LibMemberCategory;
import com.library.management.service.LibMemberService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class LibMemberController {
    private final LibMemberService memberService;

    public LibMemberController(LibMemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping("/api/library/categories")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_STUDENT_SELF')")
    public List<LibMemberCategory> listCategories() {
        return memberService.listCategories();
    }

    @PostMapping("/api/library/categories")
    @PreAuthorize("hasAuthority('LIBRARY_MEMBER_MANAGE')")
    public LibMemberCategory upsertCategory(@Valid @RequestBody CategoryUpsertRequest request) {
        return memberService.upsertCategory(request);
    }

    @GetMapping("/api/library/members")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION', 'LIBRARY_MEMBER_MANAGE')")
    public PageResponse<MemberView> searchMembers(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String categoryCode,
        @RequestParam(required = false) String batchYear,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return memberService.searchMembers(q, categoryCode, batchYear, status, page, size);
    }

    @GetMapping("/api/library/members/lookup")
    @PreAuthorize("hasAnyAuthority('LIBRARY_VIEW', 'LIBRARY_CIRCULATION')")
    public MemberView lookupMember(@RequestParam String code) {
        return memberService.lookupMember(code);
    }

    @PostMapping("/api/library/members")
    @PreAuthorize("hasAuthority('LIBRARY_MEMBER_MANAGE')")
    public MemberView createMember(@Valid @RequestBody MemberUpsertRequest request) {
        return memberService.createMember(request);
    }

    @PutMapping("/api/library/members/{id}")
    @PreAuthorize("hasAuthority('LIBRARY_MEMBER_MANAGE')")
    public MemberView updateMember(@PathVariable Long id, @Valid @RequestBody MemberUpsertRequest request) {
        return memberService.updateMember(id, request);
    }

    @PostMapping("/api/library/members/{id}/provision-login")
    @PreAuthorize("hasAuthority('LIBRARY_MEMBER_MANAGE')")
    public MemberView provisionLogin(@PathVariable Long id, @RequestBody(required = false) Map<String, String> payload) {
        String pwd = payload != null ? payload.get("initialPassword") : null;
        return memberService.provisionLoginForMember(id, pwd);
    }

    @PostMapping("/api/library/members/import-csv")
    @PreAuthorize("hasAuthority('LIBRARY_MEMBER_MANAGE')")
    public CsvImportResult importMembersCsv(@RequestBody Map<String, Object> payload) {
        String csv = payload.get("csv") != null ? String.valueOf(payload.get("csv")) : "";
        boolean createLogins = Boolean.TRUE.equals(payload.get("createLogins"));
        String defaultPwd = payload.get("defaultPassword") != null ? String.valueOf(payload.get("defaultPassword")) : null;
        return memberService.importMembersCsv(csv, createLogins, defaultPwd);
    }

    @PostMapping("/api/library/members/promote-batch")
    @PreAuthorize("hasAuthority('LIBRARY_MEMBER_MANAGE')")
    public Map<String, Object> promoteBatch(@Valid @RequestBody BatchPromoteRequest request) {
        int updated = memberService.promoteOrGraduateBatch(request);
        return Map.of("updatedCount", updated);
    }
}
