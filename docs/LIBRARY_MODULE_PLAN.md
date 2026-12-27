# Academic / Medical College Library Module — Architecture & Implementation Plan

> **Purpose:** Comprehensive architecture, deployment options, student login analysis, database schema, and phased rollout plans for running a library serving **500+ students** (plus faculty/staff), tailored to the current Spring Boot 3.5.7 / Java 21 / MySQL 8.4 / React 18 HMS stack.  
> **Note:** Planning document only — **no application code or database changes have been made**.

---

## 1. Executive Summary & Impact Assessment on Existing HMS

### 1.1 Target Scale (500+ Students & After-Hours Usage)
- **Active Members:** ~500–1,000 (UG/PG students, interns, faculty, staff).
- **Catalog Volume:** ~2,000–10,000 Book Titles (~5,000–30,000 physical copies).
- **Transaction Volume:** ~100–300 checkouts/returns per day; peak usage after college hours when hospital OP registration load is normal/low.

### 1.2 Can the Current HMS Handle It Without Affecting Patient Registration?
**Yes — cleanly.** Verified against the current codebase:
- **Database Pool & Auth (`application.properties`, `JwtAuthenticationFilter.java`, `AuthPrincipalCache.java`):** HikariCP is configured with `maximum-pool-size=50`, `SecurityConfig` uses `SessionCreationPolicy.STATELESS`, and `AuthPrincipalCache` caches user principals/permissions in a 60-second `ConcurrentHashMap` (< 1 MB RAM for 500 users).
- **User Administration (`UserAdminService.java`):** `listUsers` is already paginated (`PageRequest`, max size 100).
- **Frontend Splitting (`App.jsx`):** Modules load lazily via `React.lazy` (`moduleLoaders`), so OP Registration, Billing, IP, and Pharmacy users never download library UI code.
- **Login Burst Handling (`AuthService.java`):** `BCryptPasswordEncoder` takes ~80–120 ms per login; even 50 simultaneous logins clear in ~1–2 seconds on a multi-core server.

### 1.3 Mandatory Guardrails (If Deployed Inside Current HMS)
To ensure Library operations can **never** interfere with Patient Registration:
1. **Separate Tables & Sequences:** Use `lib_*` tables with zero foreign keys or joins to `patients` / `op_consultations`. Use distinct `IdSequenceService` keys (e.g., `LIB_ACC`, `LIB_TXN`, `LIB_FINE`) so `PMRN`/`OPID` locks are never touched.
2. **No `synchronized` Service Methods:** Lock only the single `lib_book_copies` row (`SELECT ... FOR UPDATE` or `@Version`) during Issue/Return.
3. **SQL Aggregation & Pagination Only:** Use `Page<T>` and SQL `COUNT`/`GROUP BY` for all reports and searches — never `.findAll()` in JVM heap.
4. **External File Storage for E-Books:** Never store large PDFs as MySQL `BLOB`s; store on disk and serve statically via Nginx.

---

## 2. Key Architectural Decisions (Compare & Choose Later)

### 2.1 Decision 1: Deployment Topology

| Option | How It Works | Effect on OP Registration | Pros | Cons | Best When |
|---|---|---|---|---|---|
| **D1. Inside Current HMS** *(Same Spring Boot + Same MySQL DB)* | Add `Library*` backend packages, `lib_*` tables, and lazy-loaded `LibraryModule.jsx`. | Zero runtime slowdown; **however, deploying library updates restarts the HMS backend (~10–20s)**. | Fastest to build; reuses auth, `IdSequenceService`, Nginx, backups, and UI shell. | Library code deploys require restarting HMS; if students get logins, they sit in `app_user`. | **Only Library Staff log in** and brief off-hour maintenance restarts are acceptable. |
| **D2. Same Spring Boot + Separate `library_db`** | Two JPA `DataSource` / `EntityManagerFactory` beans in one app. | Same restart coupling as D1. | Logical DB separation. | Extra Spring multi-datasource complexity with little isolation gain. | **Not recommended.** |
| **D3. Separate Spring Boot + Separate `library_db`** *(Same Server / Docker Network)* | Independent Spring Boot service (e.g., port `8081`) + `library_db` in MySQL 8.4, routed via Nginx (`/library/`). | **100% isolated.** Library restarts, imports, or student traffic can never touch OP Registration. | Complete fault, deployment, and security isolation; independent backups and scaling. | One extra container/service and separate auth setup (or shared JWT secret). | **OP Registration is 24×7** OR **all 500+ students get individual logins**. |

---

### 2.2 Decision 2: Student Login Model (Do 500+ Students Need Passwords?)

In a library system, **Member Records (`lib_members`)** and **Login Accounts (`app_user`)** are separate concepts.

| Option | Who Logs In? | How Students Use the Library | Operational & Security Notes |
|---|---|---|---|
| **L1. Staff-Only Logins** *(Fastest Launch)* | Only Librarians / Assistants (2–5 accounts). | Students bring their **College ID Card** (barcode) or Roll No to the desk. Librarian scans Student ID → scans Book barcode. | **Zero password-reset tickets**; zero clutter in `app_user`; go live immediately. |
| **L2. Staff Logins + Public OPAC Search** *(Recommended Sweet Spot)* | Only Library Staff log in with passwords. | Adds a **read-only public search page** where any student on campus Wi-Fi/web checks book availability & rack location from their phone after college hours (no password). Optional desk kiosk checks active loans by scanning Student ID. | Students get what they need most after hours (checking availability before walking in) with **0 student passwords to manage**. |
| **L3. Full Individual Logins for 500+ Students** | Librarians + all 500+ students (Username = Roll No). | Required **only if** students must **Reserve/Hold** checked-out books online from home/hostel or download gated **E-Books / Question Banks**. | Technically easy for the server, **but** note: `AuthService` locks accounts after `MAX_FAILED_ATTEMPTS = 5` (needs Librarian password reset/unlock tool), requires strict `LIBRARY_STUDENT` RBAC isolation, and batch deactivation on graduation. Prefer **D3** if choosing **L3**. |

---

### 2.3 Decision 3: Feature Scope Tiers

| Plan | Timeline | Core Scope | Best For |
|---|---|---|---|
| **Plan A: Lean Circulation (MVP)** | **2–3 Weeks** | Book Title & Copy Master, Barcode/Accession label PDFs, 500+ Student CSV import, Barcode Issue/Return/Renew desk, Auto-fines & waivers, Overdue & **No-Dues Certificate** reports. | Replacing paper registers quickly this month. |
| **Plan B: Complete Academic Library** *(Recommended)* | **4–6 Weeks** | Everything in Plan A **plus**: Student OPAC search (and optional Holds), Acquisitions (Vendor Invoice → Bulk Accession generation), Periodicals/Journals check-in, Annual Barcode **Stock Verification**, and automated overdue notifications. | Full long-term academic/medical college library operations. |
| **Plan C: Smart Self-Service & Digital** | **8–10 Weeks** | Everything in Plan B **plus**: Reading Room **Gate Check-In** (after-hours occupancy analytics), Digital E-Library / Question Paper PDF repository, NMC/NAAC accreditation dashboards, and optional self-checkout kiosk/RFID. | Digital repository + reading-room analytics + accreditation reporting. |

---

## 3. Core Architecture: Titles vs. Physical Copies

A library must **never** model a book as a single row with a `quantity` number. Always separate **1 Catalog Title → Many Physical Copies**:

- **Catalog Title (`lib_book_titles`):** Bibliographic metadata shared by all copies (ISBN-13, Title, Authors, Publisher, Edition, Year, Department/Subject, Call Number, Category).
- **Physical Copy (`lib_book_copies`):** One row per physical book on the shelf with its own unique `accession_no` (e.g., `ACC-2026-000142`), `barcode`, `rack_location`, `circulation_type` (`LENDABLE` vs `REFERENCE_ONLY`), `condition_status`, and `status` (`AVAILABLE`, `ISSUED`, `RESERVED`, `LOST`, `WEEDED`).

**Benefits:**
- Track exactly which student damaged or lost copy `#3`.
- Keep Copy `#1` as `REFERENCE_ONLY` (in-library reading) while lending Copies `#2–#5`.
- Perform annual shelf stock audits simply by scanning physical book barcodes.

---

## 4. Database Schema Blueprint (12 Core Tables)

### 4.1 Catalog & Inventory
1. **`lib_book_titles`**
   - `id`, `isbn13` (indexed), `title`, `subtitle`, `authors`, `publisher`, `edition`, `pub_year`, `language`, `pages`, `department`, `subject`, `call_number`, `category` (`TEXTBOOK | REFERENCE | JOURNAL | THESIS | QUESTION_BANK`), `active`, `created_at`, `updated_at`
   - Indexes: `(title)`, `(authors)`, `(isbn13)`, `(department, subject)` (or MySQL `FULLTEXT` on `title, authors, subject`).
2. **`lib_book_copies`**
   - `id`, `title_id` (FK), `accession_no` (unique), `barcode` (unique), `acquisition_id` (nullable FK), `rack_location`, `price`, `circulation_type` (`LENDABLE | REFERENCE_ONLY`), `condition_status` (`GOOD | FAIR | DAMAGED | BINDING`), `status` (`AVAILABLE | ISSUED | RESERVED | LOST | WEEDED`), `notes`, `version` (`@Version`), `created_at`
   - Indexes: `uk_lib_copy_accession`, `uk_lib_copy_barcode`, `idx_lib_copy_title_status (title_id, status)`.

### 4.2 Members & Policy Rules (500+ Students + Faculty)
3. **`lib_member_categories`**
   - `id`, `code` (`UG_STUDENT | PG_STUDENT | INTERN | FACULTY | STAFF`), `name`, `max_books` (e.g., `3 / 5 / 10`), `loan_days` (e.g., `14 / 21 / 30`), `max_renewals`, `daily_fine_amount`, `grace_days`, `max_fine_cap`, `active`
4. **`lib_members`**
   - `id`, `member_code` (Roll No / Employee ID, unique), `barcode` (unique), `full_name`, `category_id` (FK), `department`, `batch_year`, `semester_or_year`, `mobile`, `email`, `status` (`ACTIVE | SUSPENDED | GRADUATED | LEFT`), `user_id` (nullable, only if L3 logins enabled), `created_at`, `updated_at`
   - Indexes: `uk_lib_member_code`, `uk_lib_member_barcode`, `idx_lib_member_batch (batch_year, status)`.

### 4.3 Circulation, Reservations & Fines
5. **`lib_circulation_txns`**
   - `id`, `txn_no` (unique), `copy_id` (FK), `member_id` (FK), `issued_at`, `due_date`, `returned_at`, `renewal_count`, `status` (`ISSUED | RETURNED | OVERDUE | LOST_SETTLED`), `issued_by`, `returned_to`, `remarks`
   - Indexes: `idx_lib_txn_member_status (member_id, status)`, `idx_lib_txn_copy_status (copy_id, status)`, `idx_lib_txn_due (status, due_date)`.
   - **Integrity Rule:** During `issueBook`, lock the `lib_book_copies` row (`FOR UPDATE`), verify `status == 'AVAILABLE'` and `circulation_type == 'LENDABLE'`, verify active loans < `max_books` and unpaid fines <= policy threshold, then atomically set copy `status = 'ISSUED'` and insert `lib_circulation_txns`.
6. **`lib_reservations`** *(Plan B)*
   - `id`, `title_id` (FK), `member_id` (FK), `requested_at`, `allocated_copy_id` (nullable FK), `hold_expires_at`, `status` (`QUEUED | READY | FULFILLED | EXPIRED | CANCELLED`)
7. **`lib_fines`**
   - `id`, `fine_no` (unique), `txn_id` (FK), `member_id` (FK), `fine_type` (`OVERDUE | DAMAGE | LOST`), `assessed_amount`, `paid_amount`, `waived_amount`, `waive_reason`, `waived_by`, `status` (`UNPAID | PARTIAL | PAID | WAIVED`), `receipt_no`, `settled_at`, `settled_by`
   - **Calculation Rule:** Compute overdue days **deterministically** at view/return time (`max(0, returnDate - dueDate - graceDays)`, optionally skipping configured library holidays in `lib_holidays`) so fines are always accurate even if a nightly job did not run.
8. **`lib_clearance_certificates`**
   - `id`, `certificate_no` (unique), `member_id` (FK), `issued_at`, `issued_by`, `remarks`
   - **Rule:** Blocked if member has any `ISSUED`/`OVERDUE` books or `UNPAID`/`PARTIAL` fines.

### 4.4 Acquisitions, Stock Audits & Reading Room
9. **`lib_acquisitions`** *(Plan B)*
   - `id`, `po_or_invoice_no`, `vendor_name`, `invoice_date`, `total_amount`, `remarks`, `created_by`, `created_at`
10. **`lib_stock_audits`** *(Plan B)*
    - `id`, `audit_name`, `started_at`, `closed_at`, `started_by`, `status` (`OPEN | CLOSED`), `total_expected`, `total_found`, `total_missing`
11. **`lib_stock_audit_scans`** *(Plan B)*
    - `id`, `audit_id` (FK), `copy_id` (FK), `scanned_at`, `scanned_by` (unique `(audit_id, copy_id)`)
12. **`lib_gate_logs`** *(Plan C — After-Hours Reading Room)*
    - `id`, `member_id` (FK), `entry_at`, `exit_at`, `device_label`

---

## 5. Backend, Frontend & Operational Design

### 5.1 Backend Endpoints & RBAC
- **Permissions (`AppPermission`):**
  - `LIBRARY_VIEW` — View catalog & circulation status
  - `LIBRARY_CIRCULATION` — Issue, return, renew, collect fine, issue No-Dues
  - `LIBRARY_CATALOG_MANAGE` — Add/edit titles, copies, acquisitions, stock audits
  - `LIBRARY_MEMBER_MANAGE` — Manage 500+ students, CSV import, batch promotion
  - `LIBRARY_FINE_WAIVE` — Waive/adjust overdue or damage fines (audit-logged)
  - `LIBRARY_REPORTS` — Circulation, overdue, fine collection, audit reports
  - `LIBRARY_STUDENT_SELF` — *(Only if L3 enabled)* Search catalog, view own loans/fines, place holds
- **Core REST Groups (`/api/library/**`):**
  - `/api/library/catalog/**` — Search titles, copy CRUD, accession barcode batch generation, public OPAC endpoint
  - `/api/library/circulation/**` — `POST /issue`, `POST /return`, `POST /renew`, active loans lookup
  - `/api/library/members/**` — Member CRUD, `POST /import-csv`, `POST /promote-batch`, `POST /no-dues/{memberId}`
  - `/api/library/fines/**` — List unpaid, `POST /pay`, `POST /waive`
  - `/api/library/reports/**` — Paginated issued/overdue, daily fine collection, most-borrowed titles, audit discrepancy list

### 5.2 Frontend Screens (`LibraryModule.jsx`)
Lazy-loaded via `React.lazy` in `App.jsx` (or standalone React build if D3):
1. **Circulation Desk (Default Tab — Barcode-First):**
   - **Issue Mode:** Focus stays in scan box → scan Student ID barcode (displays photo/name/batch/current loans/unpaid fines) → scan 1 or more Book barcodes → instant Issue (`Enter` key workflow, < 2 sec per book).
   - **Return Mode:** Scan Book barcode directly (no Student ID needed) → shows borrower, due date, overdue days, fine due → 1-click **Return** or **Return & Pay Fine**.
2. **Catalog & Barcode Labels:**
   - Add Book Title + Bulk-add Copies (`startCount`, auto-assigns `ACC-...`) + print sticker sheets via `jspdf` (Code128 accession barcode + spine call number).
3. **Members & Bulk Import:**
   - Upload 500+ students via CSV (`member_code, full_name, category_code, department, batch_year, mobile, email`), print library barcode cards if students lack existing ID barcodes, and run yearly batch promotions (`Year 1 → Year 2 → Graduated`).
4. **Fines & No-Dues Clearance:**
   - Collect/waive fines with PDF receipt (`jspdf`), verify zero dues, and print **No-Dues Certificate** before exams or graduation.
5. **Reports & Stock Audit:**
   - Currently Issued, Overdue Defaulters (filter by batch/department), Daily Fine Collection, Reference/Missing Audit scanner view.
6. **Student OPAC View** *(L2/L3)*:
   - Clean mobile-friendly search by Title, Author, ISBN, or Department showing live availability (`Available: 3 / 5 — Rack B-2`).

### 5.3 Physical & Hardware Checklist (Low-Cost Setup)
- **2× USB 1D/2D Barcode Scanners** (keyboard-wedge mode — works out-of-the-box in any browser input).
- **1× Thermal Barcode Label Printer** (for book accession stickers & spine labels).
- **Student ID Cards:** Reuse existing college/hospital ID card barcodes, or print Code128 stickers from the Members module.

---

## 6. Recommended Phased Rollout (6 Weeks)

| Phase | Weeks | Deliverables |
|---|---|---|
| **Phase 1: Core Desk & Go-Live** | Weeks 1–3 | Catalog & Copy master, barcode sticker PDFs, 500+ student CSV import, Issue/Return/Renew desk, deterministic overdue fines + receipts, Overdue & No-Dues reports. |
| **Phase 2: Self-Service & Audit** | Weeks 4–5 | Public/Student OPAC search (L2) + optional Holds (L3), Acquisitions/Vendor invoices, Annual Barcode Stock Verification, Overdue reminder export/notifications. |
| **Phase 3: After-Hours & Digital** | Week 6+ | Reading Room gate check-in log (`lib_gate_logs`), E-Library/Question Bank PDF repository (disk + Nginx), Accreditation summary reports. |

---

## 7. Quick Decision Checklist (Fill When Ready to Start)

1. **Deployment:** `[ ] D1 Inside Current HMS`  |  `[ ] D3 Separate Spring Boot + library_db`
2. **Student Access:** `[ ] L1 Staff-Only`  |  `[ ] L2 Staff + Public Search (No Student Passwords)`  |  `[ ] L3 Full 500+ Student Logins`
3. **Scope:** `[ ] Plan A (MVP)`  |  `[ ] Plan B (Academic Full — Recommended)`  |  `[ ] Plan C (Smart + Digital)`
4. **Borrowing Rules Confirmation:** UG (`__` books / `__` days), PG (`__` books / `__` days), Faculty (`__` books / `__` days), Daily Fine (`₹__`), Grace Days (`__`).
5. **Existing Data:** `[ ] Have Book & Student Excel/CSV ready for import`  |  `[ ] Starting fresh`
