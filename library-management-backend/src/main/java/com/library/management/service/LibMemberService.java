package com.library.management.service;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.LibMember;
import com.library.management.entity.LibMemberCategory;
import com.library.management.entity.LibRole;
import com.library.management.entity.LibUser;
import com.library.management.repository.*;
import com.library.management.security.AuthPrincipalCache;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class LibMemberService {
    private final LibMemberRepository memberRepository;
    private final LibMemberCategoryRepository categoryRepository;
    private final LibUserRepository userRepository;
    private final LibRoleRepository roleRepository;
    private final LibCirculationTxnRepository txnRepository;
    private final LibFineRepository fineRepository;
    private final LibFeeService feeService;
    private final PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private AuthPrincipalCache principalCache;

    public LibMemberService(
        LibMemberRepository memberRepository,
        LibMemberCategoryRepository categoryRepository,
        LibUserRepository userRepository,
        LibRoleRepository roleRepository,
        LibCirculationTxnRepository txnRepository,
        LibFineRepository fineRepository,
        LibFeeService feeService,
        PasswordEncoder passwordEncoder
    ) {
        this.memberRepository = memberRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.txnRepository = txnRepository;
        this.fineRepository = fineRepository;
        this.feeService = feeService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<LibMemberCategory> listCategories() {
        return categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "code"));
    }

    @Transactional
    public LibMemberCategory upsertCategory(CategoryUpsertRequest req) {
        String code = req.code().trim().toUpperCase();
        LibMemberCategory cat = categoryRepository.findByCodeIgnoreCase(code).orElseGet(LibMemberCategory::new);
        cat.setCode(code);
        cat.setName(req.name().trim());
        cat.setMaxBooks(Math.max(1, req.maxBooks()));
        cat.setLoanDays(Math.max(1, req.loanDays()));
        cat.setMaxRenewals(Math.max(0, req.maxRenewals()));
        cat.setDailyFineAmount(req.dailyFineAmount() != null ? req.dailyFineAmount() : BigDecimal.ZERO);
        cat.setGraceDays(Math.max(0, req.graceDays()));
        cat.setMaxFineCap(req.maxFineCap() != null ? req.maxFineCap() : BigDecimal.ZERO);
        cat.setActive(true);
        return categoryRepository.save(cat);
    }

    @Transactional(readOnly = true)
    public PageResponse<MemberView> searchMembers(String q, String categoryCode, String batchYear, String status, int page, int size) {
        PageRequest pageable = PageRequest.of(
            Math.max(0, page),
            Math.max(1, Math.min(size, 100)),
            Sort.by(Sort.Direction.ASC, "memberCode")
        );
        Page<LibMember> result = memberRepository.search(
            trimToNull(q), trimToNull(categoryCode), trimToNull(batchYear), trimToNull(status), pageable
        );
        return PageResponse.from(result, this::toMemberView);
    }

    @Transactional(readOnly = true)
    public MemberView lookupMember(String codeOrBarcode) {
        String code = codeOrBarcode == null ? "" : codeOrBarcode.trim();
        LibMember member = memberRepository.findByMemberCodeOrBarcode(code)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found: " + code));
        return toMemberView(member);
    }

    @Transactional
    public MemberView createMember(MemberUpsertRequest req) {
        String code = req.memberCode().trim().toUpperCase();
        if (memberRepository.findByMemberCodeIgnoreCase(code).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Member code already exists: " + code);
        }
        String barcode = req.barcode() != null && !req.barcode().isBlank()
            ? req.barcode().trim().toUpperCase() : code;
        if (memberRepository.findByBarcodeIgnoreCase(barcode).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Member barcode already exists: " + barcode);
        }
        LibMemberCategory cat = categoryRepository.findByCodeIgnoreCase(req.categoryCode().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category: " + req.categoryCode()));

        LibMember member = new LibMember();
        member.setMemberCode(code);
        member.setBarcode(barcode);
        member.setFullName(req.fullName().trim());
        member.setCategory(cat);
        member.setDepartment(trimToNull(req.department()));
        member.setBatchYear(trimToNull(req.batchYear()));
        member.setSemesterOrYear(trimToNull(req.semesterOrYear()));
        member.setMobile(trimToNull(req.mobile()));
        member.setEmail(trimToNull(req.email()));
        member.setStatus(req.status() != null && !req.status().isBlank() ? req.status().trim().toUpperCase() : "ACTIVE");

        if (req.createLogin()) {
            member.setUser(provisionStudentLogin(member, req.initialPassword()));
        }
        return toMemberView(memberRepository.save(member));
    }

    @Transactional
    public MemberView updateMember(Long id, MemberUpsertRequest req) {
        LibMember member = memberRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        LibMemberCategory cat = categoryRepository.findByCodeIgnoreCase(req.categoryCode().trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category: " + req.categoryCode()));
        member.setFullName(req.fullName().trim());
        member.setCategory(cat);
        member.setDepartment(trimToNull(req.department()));
        member.setBatchYear(trimToNull(req.batchYear()));
        member.setSemesterOrYear(trimToNull(req.semesterOrYear()));
        member.setMobile(trimToNull(req.mobile()));
        member.setEmail(trimToNull(req.email()));
        if (req.status() != null && !req.status().isBlank()) {
            String nextStatus = req.status().trim().toUpperCase();
            member.setStatus(nextStatus);
            if (member.getUser() != null) {
                boolean activeLogin = "ACTIVE".equals(nextStatus);
                member.getUser().setActive(activeLogin);
                member.getUser().setTokenVersion(member.getUser().getTokenVersion() + 1L);
                userRepository.save(member.getUser());
                if (principalCache != null) principalCache.evict(member.getUser().getId());
            }
        }
        if (req.createLogin() && member.getUser() == null) {
            member.setUser(provisionStudentLogin(member, req.initialPassword()));
        }
        return toMemberView(memberRepository.save(member));
    }

    @Transactional
    public MemberView provisionLoginForMember(Long memberId, String initialPassword) {
        LibMember member = memberRepository.findById(memberId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
        if (member.getUser() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Member already has a login account");
        }
        member.setUser(provisionStudentLogin(member, initialPassword));
        return toMemberView(memberRepository.save(member));
    }

    @Transactional
    public CsvImportResult importMembersCsv(String csvText, boolean createLogins, String defaultPassword) {
        if (csvText == null || csvText.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CSV content is empty");
        }
        String[] lines = csvText.split("\\r?\\n");
        int total = 0;
        int imported = 0;
        int skipped = 0;
        int loginsCreated = 0;
        List<String> errors = new ArrayList<>();

        for (int idx = 0; idx < lines.length; idx++) {
            String raw = lines[idx].trim();
            if (raw.isEmpty()) continue;
            if (idx == 0 && raw.toLowerCase().contains("member_code") && raw.toLowerCase().contains("name")) {
                continue; // header
            }
            total++;
            try {
                // Expected: member_code,full_name,category_code,department,batch_year,semester_or_year,mobile,email,password(optional)
                String[] cols = LibCatalogService.parseCsvLine(raw);
                if (cols.length < 3) {
                    skipped++;
                    errors.add("Row " + (idx + 1) + ": minimum columns are member_code,full_name,category_code");
                    continue;
                }
                String memberCode = cols[0].trim().toUpperCase();
                if (memberRepository.findByMemberCodeIgnoreCase(memberCode).isPresent()) {
                    skipped++;
                    errors.add("Row " + (idx + 1) + ": duplicate member_code " + memberCode);
                    continue;
                }
                String catCode = cols[2].trim().toUpperCase();
                LibMemberCategory cat = categoryRepository.findByCodeIgnoreCase(catCode)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown category " + catCode));

                LibMember m = new LibMember();
                m.setMemberCode(memberCode);
                m.setBarcode(memberCode);
                m.setFullName(cols[1].trim());
                m.setCategory(cat);
                m.setDepartment(trimToNull(col(cols, 3)));
                m.setBatchYear(trimToNull(col(cols, 4)));
                m.setSemesterOrYear(trimToNull(col(cols, 5)));
                m.setMobile(trimToNull(col(cols, 6)));
                m.setEmail(trimToNull(col(cols, 7)));
                m.setStatus("ACTIVE");

                if (createLogins) {
                    String rowPwd = trimToNull(col(cols, 8));
                    String pwd = rowPwd != null ? rowPwd : (defaultPassword != null && !defaultPassword.isBlank() ? defaultPassword : memberCode);
                    m.setUser(provisionStudentLogin(m, pwd));
                    loginsCreated++;
                }
                memberRepository.save(m);
                imported++;
            } catch (Exception ex) {
                skipped++;
                errors.add("Row " + (idx + 1) + ": " + ex.getMessage());
            }
        }
        return new CsvImportResult(total, imported, skipped, loginsCreated, errors);
    }

    @Transactional
    public int promoteOrGraduateBatch(BatchPromoteRequest req) {
        List<LibMember> members = memberRepository.findByBatchYearAndStatus(req.currentBatchYear().trim(), "ACTIVE");
        int count = 0;
        for (LibMember m : members) {
            if (req.markGraduated()) {
                m.setStatus("GRADUATED");
                if (m.getUser() != null) {
                    m.getUser().setActive(false);
                    m.getUser().setTokenVersion(m.getUser().getTokenVersion() + 1L);
                    userRepository.save(m.getUser());
                    if (principalCache != null) principalCache.evict(m.getUser().getId());
                }
            } else {
                if (req.newBatchYear() != null && !req.newBatchYear().isBlank()) {
                    m.setBatchYear(req.newBatchYear().trim());
                }
                if (req.newSemesterOrYear() != null && !req.newSemesterOrYear().isBlank()) {
                    m.setSemesterOrYear(req.newSemesterOrYear().trim());
                }
            }
            memberRepository.save(m);
            count++;
        }
        return count;
    }

    private LibUser provisionStudentLogin(LibMember member, String rawPassword) {
        String username = member.getMemberCode();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Login username already exists: " + username);
        }
        String pwd = rawPassword != null && !rawPassword.isBlank() ? rawPassword.trim() : username;
        if (pwd.length() < 6) {
            pwd = pwd + "@123";
        }
        LibRole studentRole = roleRepository.findByCode("STUDENT")
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "STUDENT role not seeded"));
        LibUser u = new LibUser();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(pwd));
        u.setFullName(member.getFullName());
        u.setEmail(member.getEmail());
        u.setRole(studentRole);
        u.setActive("ACTIVE".equals(member.getStatus()));
        u.setPasswordChangeRequired(true);
        return userRepository.save(u);
    }

    public MemberView toMemberView(LibMember m) {
        long activeLoans = txnRepository.countByMemberIdAndStatus(m.getId(), "ISSUED");
        BigDecimal unpaidFines = fineRepository.sumUnpaidByMemberId(m.getId());
        BigDecimal depositBalance = feeService.getDepositBalance(m.getId());
        LibFeeService.SubscriptionStatusInfo subInfo = feeService.getSubscriptionStatusInfo(
            m.getId(), m.getCategory().getCode()
        );
        return new MemberView(
            m.getId(),
            m.getMemberCode(),
            m.getBarcode(),
            m.getFullName(),
            m.getCategory().getCode(),
            m.getCategory().getName(),
            m.getCategory().getMaxBooks(),
            m.getCategory().getLoanDays(),
            m.getDepartment(),
            m.getBatchYear(),
            m.getSemesterOrYear(),
            m.getMobile(),
            m.getEmail(),
            m.getStatus(),
            m.getUser() != null,
            m.getUser() != null ? m.getUser().getId() : null,
            m.getUser() != null && m.getUser().isLocked(),
            activeLoans,
            unpaidFines != null ? unpaidFines : BigDecimal.ZERO,
            depositBalance,
            subInfo.status(),
            subInfo.validTo()
        );
    }

    private static String col(String[] cols, int i) {
        return i < cols.length ? cols[i] : "";
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
