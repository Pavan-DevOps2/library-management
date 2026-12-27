package com.library.management.service;

import com.library.management.entity.*;
import com.library.management.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class LibSeedService {
    private final LibPermissionRepository permissionRepository;
    private final LibRoleRepository roleRepository;
    private final LibUserRepository userRepository;
    private final LibMemberCategoryRepository categoryRepository;
    private final LibMemberRepository memberRepository;
    private final LibBookTitleRepository titleRepository;
    private final LibBookCopyRepository copyRepository;
    private final LibFeePlanRepository feePlanRepository;
    private final LibMemberDepositLedgerRepository depositRepository;
    private final LibMemberSubscriptionRepository subscriptionRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    @Value("${app.auth.seed-demo-users:false}")
    private boolean seedDemoUsers;

    public LibSeedService(
        LibPermissionRepository permissionRepository,
        LibRoleRepository roleRepository,
        LibUserRepository userRepository,
        LibMemberCategoryRepository categoryRepository,
        LibMemberRepository memberRepository,
        LibBookTitleRepository titleRepository,
        LibBookCopyRepository copyRepository,
        LibFeePlanRepository feePlanRepository,
        LibMemberDepositLedgerRepository depositRepository,
        LibMemberSubscriptionRepository subscriptionRepository,
        PasswordEncoder passwordEncoder,
        Environment environment
    ) {
        this.permissionRepository = permissionRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.memberRepository = memberRepository;
        this.titleRepository = titleRepository;
        this.copyRepository = copyRepository;
        this.feePlanRepository = feePlanRepository;
        this.depositRepository = depositRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedCoreData() {
        Map<String, LibPermission> perms = new LinkedHashMap<>();
        perms.put("LIBRARY_VIEW", ensurePerm("LIBRARY_VIEW", "View Library Catalog & Status", "LIBRARY"));
        perms.put("LIBRARY_CIRCULATION", ensurePerm("LIBRARY_CIRCULATION", "Issue, Return, Renew & Fines", "LIBRARY"));
        perms.put("LIBRARY_CATALOG_MANAGE", ensurePerm("LIBRARY_CATALOG_MANAGE", "Manage Catalog, Copies & Audits", "LIBRARY"));
        perms.put("LIBRARY_MEMBER_MANAGE", ensurePerm("LIBRARY_MEMBER_MANAGE", "Manage Members, Imports & Student Resets", "LIBRARY"));
        perms.put("LIBRARY_FINE_WAIVE", ensurePerm("LIBRARY_FINE_WAIVE", "Waive Library Fines", "LIBRARY"));
        perms.put("LIBRARY_REPORTS", ensurePerm("LIBRARY_REPORTS", "View Library Reports & Gate Logs", "LIBRARY"));
        perms.put("LIBRARY_USER_ADMIN", ensurePerm("LIBRARY_USER_ADMIN", "Manage Library Staff Accounts", "ADMIN"));
        perms.put("LIBRARY_STUDENT_SELF", ensurePerm("LIBRARY_STUDENT_SELF", "Student OPAC, Own Loans & Holds", "STUDENT"));

        ensureRole("ADMIN", "Library Administrator", perms.values());
        ensureRole("LIBRARIAN", "Chief Librarian", List.of(
            perms.get("LIBRARY_VIEW"),
            perms.get("LIBRARY_CIRCULATION"),
            perms.get("LIBRARY_CATALOG_MANAGE"),
            perms.get("LIBRARY_MEMBER_MANAGE"),
            perms.get("LIBRARY_FINE_WAIVE"),
            perms.get("LIBRARY_REPORTS")
        ));
        ensureRole("ASSISTANT", "Library Assistant", List.of(
            perms.get("LIBRARY_VIEW"),
            perms.get("LIBRARY_CIRCULATION"),
            perms.get("LIBRARY_REPORTS")
        ));
        ensureRole("STUDENT", "Student Member", List.of(
            perms.get("LIBRARY_STUDENT_SELF")
        ));

        LibMemberCategory ug = ensureCategory("UG_STUDENT", "Undergraduate Student", 3, 14, 1, "2.00", 1, "500.00");
        LibMemberCategory pg = ensureCategory("PG_STUDENT", "Postgraduate / Resident", 5, 21, 2, "5.00", 1, "1000.00");
        ensureCategory("INTERN", "Intern", 4, 14, 1, "2.00", 1, "500.00");
        LibMemberCategory faculty = ensureCategory("FACULTY", "Faculty & Teaching Staff", 10, 30, 2, "0.00", 7, "0.00");

        ensureFeePlan("CAUTION_UG", "UG Caution Deposit", "CAUTION_DEPOSIT", "UG_STUDENT", "2000.00", null, true, false);
        ensureFeePlan("CAUTION_PG", "PG Caution Deposit", "CAUTION_DEPOSIT", "PG_STUDENT", "3000.00", null, true, false);
        LibFeePlan subUg = ensureFeePlan("SUB_UG_ANNUAL", "UG Annual Library Subscription", "SUBSCRIPTION", "UG_STUDENT", "1000.00", 365, false, true);
        LibFeePlan subPg = ensureFeePlan("SUB_PG_ANNUAL", "PG Annual Library Subscription", "SUBSCRIPTION", "PG_STUDENT", "1500.00", 365, false, true);

        if (seedDemoUsers || environment.acceptsProfiles(Profiles.of("local-demo"))) {
            seedDemoEnvironment(ug, pg, faculty, subUg, subPg);
        }
    }

    private void seedDemoEnvironment(LibMemberCategory ug, LibMemberCategory pg, LibMemberCategory faculty, LibFeePlan subUg, LibFeePlan subPg) {
        LibRole adminRole = roleRepository.findByCode("ADMIN").orElseThrow();
        LibRole librarianRole = roleRepository.findByCode("LIBRARIAN").orElseThrow();
        LibRole assistantRole = roleRepository.findByCode("ASSISTANT").orElseThrow();
        LibRole studentRole = roleRepository.findByCode("STUDENT").orElseThrow();

        ensureUser("libadmin", "Admin@123", "Library System Admin", "libadmin@college.edu", adminRole, false);
        ensureUser("librarian", "Lib@1234", "Chief Librarian", "librarian@college.edu", librarianRole, false);
        ensureUser("assistant", "Asst@123", "Evening Desk Assistant", "assistant@college.edu", assistantRole, false);

        LibUser stu1User = ensureUser("MBBS2026001", "Student@123", "Aarav Sharma", "aarav@college.edu", studentRole, false);
        LibMember m1 = ensureDemoMember("MBBS2026001", "Aarav Sharma", ug, "Medicine", "2026", "Year 1", "9876543210", "aarav@college.edu", stu1User);
        ensureDemoDepositAndSub(m1, new BigDecimal("2000.00"), subUg);

        LibUser stu2User = ensureUser("MBBS2026002", "Student@123", "Diya Nair", "diya@college.edu", studentRole, false);
        LibMember m2 = ensureDemoMember("MBBS2026002", "Diya Nair", ug, "Anatomy", "2026", "Year 1", "9876543211", "diya@college.edu", stu2User);
        ensureDemoDepositAndSub(m2, new BigDecimal("2000.00"), subUg);

        LibUser pgUser = ensureUser("PG2026001", "PgStu@123", "Dr. Karthik Rao", "karthik.pg@college.edu", studentRole, false);
        LibMember m3 = ensureDemoMember("PG2026001", "Dr. Karthik Rao", pg, "General Medicine", "2026", "PG Year 2", "9876543212", "karthik.pg@college.edu", pgUser);
        ensureDemoDepositAndSub(m3, new BigDecimal("3000.00"), subPg);

        LibUser facUser = ensureUser("FAC2026001", "Faculty@123", "Dr. Meera Iyer", "meera.faculty@college.edu", studentRole, false);
        ensureDemoMember("FAC2026001", "Dr. Meera Iyer", faculty, "Pharmacology", "FAC", "Professor", "9876543213", "meera.faculty@college.edu", facUser);

        if (titleRepository.count() == 0) {
            LibBookTitle t1 = new LibBookTitle();
            t1.setIsbn13("9781264268504");
            t1.setTitle("Harrison's Principles of Internal Medicine");
            t1.setAuthors("Joseph Loscalzo, Anthony Fauci, Dennis Kasper");
            t1.setPublisher("McGraw Hill");
            t1.setEdition("21st");
            t1.setPubYear(2022);
            t1.setDepartment("Medicine");
            t1.setSubject("Internal Medicine");
            t1.setCallNumber("WB 115 H318");
            t1.setCategory("TEXTBOOK");
            t1 = titleRepository.save(t1);

            for (int i = 1; i <= 3; i++) {
                LibBookCopy c = new LibBookCopy();
                c.setTitle(t1);
                c.setAccessionNo("ACC-DEMO-000" + i);
                c.setBarcode("ACC-DEMO-000" + i);
                c.setRackLocation("Rack A-1");
                c.setPrice(new BigDecimal("4500.00"));
                c.setCirculationType(i == 1 ? "REFERENCE_ONLY" : "LENDABLE");
                copyRepository.save(c);
            }

            LibBookTitle t2 = new LibBookTitle();
            t2.setIsbn13("9780323597128");
            t2.setTitle("Guyton and Hall Textbook of Medical Physiology");
            t2.setAuthors("John E. Hall, Michael E. Hall");
            t2.setPublisher("Elsevier");
            t2.setEdition("14th");
            t2.setPubYear(2021);
            t2.setDepartment("Physiology");
            t2.setSubject("Medical Physiology");
            t2.setCallNumber("QT 104 G989");
            t2.setCategory("TEXTBOOK");
            t2 = titleRepository.save(t2);

            for (int i = 4; i <= 6; i++) {
                LibBookCopy c = new LibBookCopy();
                c.setTitle(t2);
                c.setAccessionNo("ACC-DEMO-000" + i);
                c.setBarcode("ACC-DEMO-000" + i);
                c.setRackLocation("Rack B-2");
                c.setPrice(new BigDecimal("2800.00"));
                c.setCirculationType("LENDABLE");
                copyRepository.save(c);
            }
        }
    }

    private LibPermission ensurePerm(String code, String name, String moduleName) {
        return permissionRepository.findByCode(code).orElseGet(() -> {
            LibPermission p = new LibPermission();
            p.setCode(code);
            p.setName(name);
            p.setModuleName(moduleName);
            p.setActive(true);
            return permissionRepository.save(p);
        });
    }

    private LibRole ensureRole(String code, String name, Collection<LibPermission> perms) {
        return roleRepository.findByCode(code).orElseGet(() -> {
            LibRole r = new LibRole();
            r.setCode(code);
            r.setName(name);
            r.setPermissions(new HashSet<>(perms));
            return roleRepository.save(r);
        });
    }

    private LibMemberCategory ensureCategory(
        String code, String name, int maxBooks, int loanDays, int maxRenewals,
        String dailyFine, int graceDays, String maxCap
    ) {
        return categoryRepository.findByCodeIgnoreCase(code).orElseGet(() -> {
            LibMemberCategory c = new LibMemberCategory();
            c.setCode(code);
            c.setName(name);
            c.setMaxBooks(maxBooks);
            c.setLoanDays(loanDays);
            c.setMaxRenewals(maxRenewals);
            c.setDailyFineAmount(new BigDecimal(dailyFine));
            c.setGraceDays(graceDays);
            c.setMaxFineCap(new BigDecimal(maxCap));
            return categoryRepository.save(c);
        });
    }

    private LibUser ensureUser(
        String username, String rawPassword, String fullName, String email,
        LibRole role, boolean pwdChangeReq
    ) {
        return userRepository.findByUsernameIgnoreCase(username).orElseGet(() -> {
            LibUser u = new LibUser();
            u.setUsername(username);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            u.setFullName(fullName);
            u.setEmail(email);
            u.setRole(role);
            u.setPasswordChangeRequired(pwdChangeReq);
            return userRepository.save(u);
        });
    }

    private LibMember ensureDemoMember(
        String code, String name, LibMemberCategory cat, String dept,
        String batch, String sem, String mobile, String email, LibUser user
    ) {
        return memberRepository.findByMemberCodeIgnoreCase(code).orElseGet(() -> {
            LibMember m = new LibMember();
            m.setMemberCode(code);
            m.setBarcode(code);
            m.setFullName(name);
            m.setCategory(cat);
            m.setDepartment(dept);
            m.setBatchYear(batch);
            m.setSemesterOrYear(sem);
            m.setMobile(mobile);
            m.setEmail(email);
            m.setUser(user);
            return memberRepository.save(m);
        });
    }

    private LibFeePlan ensureFeePlan(
        String code, String name, String feeType, String categoryCode,
        String amount, Integer durationDays, boolean refundable, boolean blocksCirculation
    ) {
        return feePlanRepository.findByCodeIgnoreCase(code).orElseGet(() -> {
            LibFeePlan p = new LibFeePlan();
            p.setCode(code);
            p.setName(name);
            p.setFeeType(feeType);
            p.setCategoryCode(categoryCode);
            p.setAmount(new BigDecimal(amount));
            p.setDurationDays(durationDays);
            p.setRefundable(refundable);
            p.setBlocksCirculation(blocksCirculation);
            p.setActive(true);
            return feePlanRepository.save(p);
        });
    }

    private void ensureDemoDepositAndSub(LibMember member, BigDecimal depositAmt, LibFeePlan subPlan) {
        if (depositRepository.findByMemberIdOrderByCreatedAtDescIdDesc(member.getId()).isEmpty()) {
            LibMemberDepositLedger dep = new LibMemberDepositLedger();
            dep.setEntryNo("DEP-DEMO-" + member.getMemberCode());
            dep.setReceiptNo("DRCP-DEMO-" + member.getMemberCode());
            dep.setMember(member);
            dep.setEntryType("DEPOSIT_COLLECTED");
            dep.setAmount(depositAmt);
            dep.setBalanceAfter(depositAmt);
            dep.setPaymentMode("CASH");
            dep.setRemarks("Initial Demo Caution Deposit");
            dep.setCreatedBy("system");
            depositRepository.save(dep);
        }
        if (subscriptionRepository.findByMemberIdOrderByValidToDescIdDesc(member.getId()).isEmpty()) {
            LibMemberSubscription sub = new LibMemberSubscription();
            sub.setReceiptNo("SRCP-DEMO-" + member.getMemberCode());
            sub.setMember(member);
            sub.setPlan(subPlan);
            sub.setValidFrom(LocalDate.now());
            sub.setValidTo(LocalDate.now().plusDays(364));
            sub.setAmountPaid(subPlan.getAmount());
            sub.setPaymentMode("CASH");
            sub.setStatus("ACTIVE");
            sub.setCollectedBy("system");
            subscriptionRepository.save(sub);
        }
    }
}
