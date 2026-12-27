# Standalone Library Management System (500+ Students, Individual Logins)

A completely isolated **Spring Boot 3.5.7 + MySQL 8.4 + React 18 / Vite** Library application running independently from the Hospital Management System:
- **MySQL Database:** `library_db` on port `3308` (via `library-docker-compose.yml`)
- **Backend API:** `library-management-backend` on port `8081`
- **Frontend Web App:** `library-management-frontend` on port `5174`

---

## 1. Start Dedicated MySQL Database

From the workspace root:
```powershell
docker compose -f library-docker-compose.yml up -d
docker ps
```

---

## 2. Start Library Backend (`:8081`)

```powershell
cd library-management-backend
$secretBytes = New-Object byte[] 64
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($secretBytes)
$env:JWT_SECRET = [Convert]::ToBase64String($secretBytes)
$rng.Dispose()
$env:APP_AUTH_SEED_DEMO_USERS = 'true'
mvn spring-boot:run
```

> Set `$env:APP_AUTH_SEED_DEMO_USERS = 'false'` in production after initial admin/librarian accounts are created.

Health check: `http://localhost:8081/api/health`

### Seeded Demo Accounts (when `SPRING_PROFILES_ACTIVE=local-demo` or `APP_AUTH_SEED_DEMO_USERS=true`)
- **Library Admin:** `libadmin` / `Admin@123`
- **Chief Librarian:** `librarian` / `Lib@1234`
- **Evening Assistant:** `assistant` / `Asst@123`
- **UG Student 1:** `MBBS2026001` / `Student@123`
- **UG Student 2:** `MBBS2026002` / `Student@123`
- **PG Student:** `PG2026001` / `PgStu@123`
- **Faculty:** `FAC2026001` / `Faculty@123`

---

## 3. Start Library Frontend (`:5174`)

```powershell
cd library-management-frontend
npm.cmd install
npm.cmd run dev
```

Open: `http://localhost:5174`

---

## 4. Bulk Importing 500+ Students with Individual Logins

In **Students, Fines & Gate → Bulk 500+ Student CSV Import**, paste or upload CSV rows:
```csv
member_code,full_name,category_code,department,batch_year,semester_or_year,mobile,email,password
MBBS2026010,Kiran Kumar,UG_STUDENT,Anatomy,2026,Year 1,9876500010,kiran@college.edu,
MBBS2026011,Meera Nair,PG_STUDENT,Medicine,2026,Year 2,9876500011,meera@college.edu,
```
- Check **Auto-create individual student logins** — each student gets a `STUDENT` role account (`username = member_code`, forced password change on first login).
- Librarians can unlock locked student accounts (after 5 failed attempts) or reset passwords directly from **Members & Logins**.
