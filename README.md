# Enterprise Employee Onboarding & Workforce Management System

**Project ID:** JAVA-W1-001 · Java Development Project Assignment, Week 1

A full-stack HR application for registering employees, running a six-stage onboarding workflow, collecting and verifying documents, managing departments and managers, and reporting on the workforce.

| Layer | Technology |
|---|---|
| Language | Java 25 (LTS) |
| Backend | Spring Boot 4.2.0 (Spring MVC, Spring Data JPA / Hibernate 7, Spring Security 7, Bean Validation) |
| Auth | JWT (HS256) via Spring Security OAuth2 Resource Server, BCrypt password hashing |
| Database | MySQL 8 · H2 in MySQL mode for automated tests only |
| Frontend | HTML5, CSS3, vanilla JavaScript (ES modules), Bootstrap 5.3.9, Bootstrap Icons |
| Build | Maven (wrapper included) |
| Tests | JUnit 5, Mockito, Spring Boot Test (MockMvc), `@DataJpaTest` · Postman collection |

---

## Contents
1. [Requirements](#1-requirements)
2. [Run with MySQL](#2-run-with-mysql)
3. [Configuration](#3-configuration)
4. [Features by module](#4-features-by-module)
5. [Roles and permissions](#5-roles-and-permissions)
6. [Architecture](#6-architecture)
7. [Database schema](#7-database-schema)
8. [REST API](#8-rest-api)
9. [Testing](#9-testing)
10. [Deployment (Railway)](#10-deployment-railway)
11. [Java concepts demonstrated](#11-java-concepts-demonstrated)
12. [Security](#12-security)
13. [Screenshots](#13-screenshots)

---

## 1. Requirements

- **JDK 25** (`java -version`). Maven is not needed; the wrapper (`./mvnw`) downloads it.
- **MySQL 8** running locally or remotely.

## 2. Run with MySQL

### One-command setup (`setup.sh`)

On Linux, WSL, or Windows using **Git Bash**:

```bash
./setup.sh                 # install, configure, test, build, run
./setup.sh --skip-tests    # same, without ./mvnw test
./setup.sh --skip-install  # never install anything; fail if JDK/MySQL missing
./setup.sh --run-only      # later runs: reuse .env + jar, just start MySQL and the app
SETUP_DEBUG=0 ./setup.sh   # hide the [DEBUG][...] lines
```

What it does:
1. **JDK 25.** Uses `JAVA_HOME`, then `.tools/jdk`, then `java` on the PATH. If none is version 25 or newer, it downloads a portable Eclipse Temurin 25 into `.tools/jdk` and checks its SHA-256. No admin rights needed.
2. **MySQL.** If MySQL is missing it installs it: `dnf install mysql-server` (Fedora/RHEL), `apt-get install mysql-server` (Ubuntu; MariaDB on plain Debian), `pacman -S mariadb` (Arch), or `winget install Oracle.MySQL` (Windows). Then it starts the service. On Windows, if MySQL has no service, the script runs it as a normal user process with its data in `.tools/mysql-data`, sets a random root password and keeps it in `.tools/mysql-admin.cnf`.
3. **Database.** Creates `onboarding_db`, loads `database/schema.sql` only when the database has no tables, and creates the user `onboarding_app` with rights on `onboarding_db` only.
4. **`.env`.** Generates the DB password and `JWT_SECRET`, asks for the first HR admin email and password, and writes `.env` with mode 600. To skip the prompts, set `SEED_ADMIN_EMAIL` and `SEED_ADMIN_PASSWORD` before running. If `.env` already exists, the script reuses it.
5. **Test, build, run.** `./mvnw test`, then `./mvnw -DskipTests package`, then `java -jar target/onboarding-0.0.1-SNAPSHOT.jar`. On Windows the script calls `mvnw.cmd` instead of `./mvnw`, because the bash wrapper can fail there with `fail to move MAVEN_HOME`.

Notes:
- MySQL admin login is tried in this order: `.tools/mysql-admin.cnf`, `sudo mysql` (socket auth), `root` with no password, and finally a prompt for the root password. The password is passed in a temporary file with mode 600, never on the command line.
- `.env` keeps `SEED_ADMIN_PASSWORD` in plain text. The app only uses it while no HR user exists, so you can remove it from `.env` after the first start.
- On Windows the MySQL process started by the script keeps running after the app stops. Stop it in Task Manager (`mysqld.exe`) if needed.
- Helper tests: `bash setup_test.sh` (38 checks, installs nothing).

### Manual setup

```bash
# 1. Create the schema (optional: Hibernate can also create tables with DDL_AUTO=update)
mysql -u root -p < database/schema.sql

# 2. Provide configuration through environment variables
export DB_URL='jdbc:mysql://localhost:3306/onboarding_db?serverTimezone=UTC'
export DB_USERNAME=root
export DB_PASSWORD='your-db-password'
export JWT_SECRET="$(openssl rand -base64 48)"      # at least 32 characters
export SEED_ADMIN_EMAIL='hr@yourcompany.com'         # first HR login, created once
export SEED_ADMIN_PASSWORD='a-strong-password'

# 3. Run
./mvnw spring-boot:run
# or build a jar:
./mvnw -DskipTests package && java -jar target/onboarding-0.0.1-SNAPSHOT.jar
```

Open <http://localhost:8080> and sign in with the HR admin you set above. On first start the app creates the 7 example departments.


## 3. Configuration

All settings live in `src/main/resources/application.properties` and read environment variables. No secrets are committed.

| Variable | Default | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP port |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | local MySQL / `root` / empty | Database connection |
| `DDL_AUTO` | `update` | Hibernate schema mode (`update`, `validate`, `none`) |
| `JWT_SECRET` | **required** | HMAC key for signing tokens, at least 32 bytes. The app refuses to start without it |
| `JWT_TTL_MINUTES` | `60` | Token lifetime |
| `UPLOAD_DIR` | `./uploads` | Folder where uploaded documents are stored (outside the web root) |
| `SEED_ADMIN_EMAIL` / `SEED_ADMIN_PASSWORD` | empty | Creates the first HR admin if no HR user exists |
| `APP_LOG_LEVEL` | `INFO` | Set `DEBUG` to see the `[DEBUG][method]` flow logs |

Upload limits: 5 MB per file (`spring.servlet.multipart.max-file-size`, `app.storage.max-file-size-bytes`).

## 4. Features by module

**Module 1: Employee Registration.** All 12 fields with client- and server-side validation, mandatory fields, duplicate-email prevention (case-insensitive, also enforced by a unique DB constraint), age ≥ 18 at joining, and an automatic **Employee ID** `EMP-<joining year>-<0001>`. Registration also creates the employee's login with a **one-time temporary password**, which must be changed at first login.

**Module 2: Employee Management.** List with search by name, employee ID or email, filters (department, status, onboarding status, joining-date range), sorting on whitelisted columns, and pagination (max 100 per page). Also: profile view, edit, **deactivate** (soft delete: the record is kept and the login disabled), and reactivate.

**Manager verification.** The manager of an employee's department can confirm that the employee's information is correct, with an optional note, or withdraw that confirmation. This is separate from HR's document verification and does not affect the onboarding stages. If any confirmed detail changes afterwards, the confirmation is cleared automatically so the manager checks again. Each change is written to the audit trail.

**Module 3: Department Management.** Create and update departments (seven are seeded), assign a department manager, allocate employees, and view active employee counts per department.

**Module 4: Onboarding Workflow.** Six stages: Registration, Document Submission, Document Verification, Department Allocation, Manager Assignment, Onboarding Completed. Stages 1–5 complete automatically from real events (registration, uploads, verification, assignment) and can also be marked or reopened by HR. Stage 6 is HR's sign-off and is blocked until stages 1–5 are done. The module also covers completion %, HR/manager remarks per stage, and a pending-onboarding list that names each record's missing stages.

**Module 5: Document Management.** Six document types (Resume, Educational certificate, Identity proof, Address proof, Photograph, Previous employment). Validation checks size, extension, and the file's **real content** (magic bytes), so an HTML file renamed to `.pdf` is rejected. Files are stored under random UUID names outside the web root. HR verifies or rejects each document (a reason is required to reject). Downloads are always served as attachments, and every re-upload is kept as submission history.

**Module 6: Dashboard.** Shows total, active, newly onboarded (last 30 days), pending onboarding, documents to verify, department-wise counts, employment-type distribution, completion rate, and recently registered employees. Every number is queried from the database at request time.

**Module 7: Search & Reporting.** Employee directory report with filters (ID/name, department, status, joining-date range) and a department-wise report. Both are available as JSON or **CSV export**, with Excel formula-injection protection.

## 5. Roles and permissions

| Capability | HR | Manager | Employee |
|---|:-:|:-:|:-:|
| Register / edit / deactivate employees | ✔ | | |
| Assign departments, managers, designations | ✔ | | |
| View employees | all | own department | self only |
| View onboarding progress | all | own department | self |
| Complete / reopen onboarding stages | ✔ | | |
| Add onboarding remarks | ✔ | own department | |
| Verify employee information (manager confirmation) | | own department | |
| Upload documents | any employee | own | own |
| Verify / reject documents | ✔ | | |
| Edit own contact, address, qualification | | ✔ | ✔ |
| Dashboard, department report | ✔ | | |
| Employee directory report + CSV | all | own department | |

Role checks use `@PreAuthorize` on controllers. Record-level checks (for example, "is this employee in the manager's department?") live in `AccessGuard`. The user's role and enabled flag are **re-read from the database on every request**, so deactivating someone or changing a manager blocks their existing token right away.

## 6. Architecture

```mermaid
flowchart LR
  B[Browser<br/>HTML + Bootstrap + JS modules] -- "fetch + Bearer JWT" --> F[Spring Security filter<br/>JWT check, DB user reload]
  F --> C[REST controllers<br/>DTO + @Valid]
  C --> S[Services<br/>business rules, AccessGuard]
  S --> R[Spring Data JPA repositories]
  R --> DB[(MySQL)]
  S --> FS[FileStorageService<br/>uploads/ UUID names]
  S --> A[AuditService<br/>employee_history]
  C --> RP[ReportService<br/>plain JDBC + thread pool]
  RP --> DB
  C -. errors .-> G[GlobalExceptionHandler<br/>uniform ApiError JSON]
```

Package layout (`com.abinfotech.onboarding`):

```
auth/        login, JWT issue + validation, CurrentUser, AccessGuard
common/      BaseEntity, ApiError, PageResponse, exceptions, GlobalExceptionHandler
config/      SecurityConfig, ReportConfig (thread pool), DataSeeder
employee/    Employee entity, history/audit, service, controller, DTOs, search specification
department/  Department entity, service (incl. manager assignment), controller
manager/     Manager entity + repository
onboarding/  OnboardingTask entity, stage enum, workflow service, controller
document/    Document entity, validation (magic bytes), file storage, service, controller
dashboard/   summary service + controller
report/      JDBC reports, CSV writer
resources/static/  login + 8 pages, css/app.css, js/api.js, js/components.js, js/pages/*.js
```

## 7. Database schema

`database/schema.sql` is the MySQL 8 DDL, **generated from the JPA entities** by Hibernate's MySQL dialect, so it always matches the code.

| Table | Purpose | Key constraints |
|---|---|---|
| `employees` | Employee information | PK `id`; unique `email`, `employee_code`; FK `department_id`, `reporting_manager_id`; indexes on name, department, joining date, status |
| `departments` | Department records | unique `name` |
| `users` | Login credentials (BCrypt) and roles | unique `email`, unique FK `employee_id` |
| `documents` | Uploaded document metadata | FK `employee_id`; unique `stored_filename`; indexes on employee+type, status |
| `onboarding_tasks` | Six checklist rows per employee | FK `employee_id`; unique (`employee_id`, `stage`) |
| `managers` | Department manager assignments | unique FK `employee_id`, unique FK `department_id` |
| `employee_history` | Audit trail of record changes | FK `employee_id`; index (`employee_id`, `created_at`) |

One-to-many relationships: department → employees, employee → documents / onboarding tasks / history rows, manager → reporting employees.

To regenerate the schema after changing entities, run the app once against MySQL with these extra arguments; Hibernate writes the DDL to `database/schema.sql` (then re-add the header comment):
```bash
./mvnw spring-boot:run "-Dspring-boot.run.arguments=\
 --spring.jpa.properties.jakarta.persistence.schema-generation.scripts.action=create \
 --spring.jpa.properties.jakarta.persistence.schema-generation.scripts.create-target=database/schema.sql \
 --spring.jpa.properties.hibernate.hbm2ddl.delimiter=; --spring.jpa.properties.hibernate.format_sql=true"

## 8. REST API

Full reference with request/response examples: **[docs/API.md](docs/API.md)**. Postman collection: **`postman/Employee-Onboarding.postman_collection.json`**.

| Method | Path | Role | Purpose |
|---|---|---|---|
| POST | `/api/auth/login` | public | Get a JWT |
| GET | `/api/auth/me` | any | Current user |
| POST | `/api/auth/change-password` | any | Change own password |
| **POST** | **`/api/employees`** | HR | Register employee |
| **GET** | **`/api/employees`** | HR, Manager | Search / filter / sort / page |
| **GET** | **`/api/employees/{id}`** | HR, Manager*, self | Profile |
| **PUT** | **`/api/employees/{id}`** | HR | Update |
| **DELETE** | **`/api/employees/{id}`** | HR | Deactivate (soft delete) |
| POST | `/api/employees/{id}/reactivate` | HR | Reactivate |
| PATCH | `/api/employees/{id}/assignment` | HR | Department (stage 4) / reporting manager (stage 5) |
| PATCH | `/api/employees/{id}/manager-verification` | Manager* | Confirm / withdraw confirmation of employee details |
| GET | `/api/employees/{id}/history` | HR | Audit trail |
| GET / PATCH | `/api/employees/me` | self | View / edit own permitted fields |
| **POST** | **`/api/departments`** | HR | Create department |
| **GET** | **`/api/departments`** | any | List with counts |
| PUT | `/api/departments/{id}` | HR | Update |
| POST | `/api/departments/{id}/manager` | HR | Assign manager |
| GET | `/api/managers` | HR | List managers |
| **POST** | **`/api/employees/{id}/documents`** | HR, self | Upload (multipart `type` + `file`) |
| **GET** | **`/api/employees/{id}/documents`** | HR, Manager*, self | Submission history |
| GET | `/api/documents/{docId}/download` | HR, Manager*, self | Download |
| PATCH | `/api/documents/{docId}/verification` | HR | Verify / reject |
| GET | `/api/documents/pending` | HR | Verification queue |
| **PATCH** | **`/api/onboarding/{id}/status`** | HR, Manager (remarks only) | Complete / reopen stage, remarks |
| **GET** | **`/api/onboarding/pending`** | HR, Manager* | Incomplete onboarding |
| GET | `/api/onboarding/{id}` | HR, Manager*, self | Progress |
| **GET** | **`/api/dashboard/summary`** | HR | Dashboard numbers |
| **GET** | **`/api/reports/employees`** | HR, Manager* | Directory (`?format=csv`) |
| GET | `/api/reports/departments` | HR | Department report (`?format=csv`) |

Bold rows are the 13 endpoints the assignment requires. *Managers are limited to their own department.

Errors always use one shape:
```json
{ "timestamp": "...", "status": 400, "error": "Bad Request", "message": "Validation failed",
  "path": "/api/employees", "fieldErrors": { "email": "must be a well-formed email address" } }
```
Status codes: 400 validation/bad input · 401 not logged in or invalid token · 403 not allowed · 404 not found · 409 duplicate · 413 file too large · 422 business rule broken · 500 unexpected (no internals leaked).

## 9. Testing

```bash
./mvnw test
```

46 JUnit tests, all passing. Each test prints `[TEST] ...` lines so you can follow the flow in the output.

| Test class | Type | Covers |
|---|---|---|
| `EmployeeServiceTest` | Service unit (Mockito) | Registration, ID generation, temp password, duplicates, age rule, audit diff, deactivation, sort/page limits |
| `OnboardingServiceTest` | Service unit | Percentages, stage ordering, stage-6 guard, reopen cascade, manager remarks-only, inactive employees |
| `DocumentValidatorTest` | Unit | Magic bytes, type rules, extension mismatch, empty/oversize, path stripping |
| `FileStorageServiceTest` | Unit (temp dir) | Random names, path traversal rejection, delete |
| `CsvWriterTest` | Unit | Quoting, CSV formula-injection neutralisation |
| `EmployeeRepositoryTest` | Repository (`@DataJpaTest`, H2) | Unique constraint, case-insensitive search, literal `%`, filters, grouped counts |
| `ApiIntegrationTest` | Full-stack (`@SpringBootTest` + MockMvc + H2) | Login success/failure, token checks, role and record access, validation errors, 404/409/422, password change, deactivated-token revocation, full upload→verify→complete workflow, manager verification rules, downloads, dashboard, CSV, department report, pagination |

**Postman:** import the collection, set `baseUrl`, run **Auth → Login as HR**, then run the folders in order (Collection Runner). The upload request needs you to pick a real PDF.

## 10. Deployment (Railway)

Railway builds Maven projects directly from GitHub with its Railpack builder.

1. Push this repository to GitHub.
2. In Railway: **New Project → Deploy from GitHub repo**, then **+ New → Database → MySQL** in the same project.
3. On the app service, set these variables (the `${{MySQL.*}}` values are Railway references to the MySQL service; check the exact names on your MySQL service's Variables tab):
   ```
   RAILPACK_JDK_VERSION=25
   DB_URL=jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?serverTimezone=UTC
   DB_USERNAME=${{MySQL.MYSQLUSER}}
   DB_PASSWORD=${{MySQL.MYSQLPASSWORD}}
   JWT_SECRET=<output of: openssl rand -base64 48>
   SEED_ADMIN_EMAIL=<your HR email>
   SEED_ADMIN_PASSWORD=<strong password>
   UPLOAD_DIR=/data/uploads
   ```
4. Add a **Volume** to the app service mounted at `/data`. Without it, uploaded documents are lost on every redeploy.
5. Set the start command if Railway doesn't detect it: `java -jar target/onboarding-0.0.1-SNAPSHOT.jar`.
6. **Settings → Networking → Generate Domain** gives you the public link for the deliverables.

If the build fails with "release version 25 not supported", the builder doesn't offer JDK 25 yet. In that case set `<java.version>21</java.version>` in `pom.xml` and `RAILPACK_JDK_VERSION=21`. The code only uses Java 21 features.

## 11. Java concepts demonstrated

| Concept | Where |
|---|---|
| Classes & objects, encapsulation | Entities with private fields and getters/setters; DTO records |
| Inheritance | `BaseEntity` → all entities; `AppException` → 6 exception types; `MagicBytesValidator` → PDF/PNG/JPEG validators |
| Abstraction | `abstract class BaseEntity`, `AppException`, `MagicBytesValidator` |
| Interfaces | `FileSignatureValidator`, `CsvExportable`, Spring Data repository interfaces |
| Polymorphism | `DocumentValidator` loops over `List<FileSignatureValidator>`; each `AppException` subclass supplies its own HTTP status; each report row writes its own CSV |
| Exception handling | Custom exception hierarchy + `@RestControllerAdvice` |
| Collections, ArrayList, HashMap, EnumMap | Dashboard counts (`HashMap`), latest document per type (`EnumMap`), audit diff (`LinkedHashMap`) |
| Streams | Dashboard, pending-stage lists, document-stage checks |
| File handling | `FileStorageService` (NIO `Files`, `Path`), `CsvWriter` (`Writer`) |
| JDBC | `ReportService`: `Connection`, `PreparedStatement` with `?` parameters, `ResultSet` |
| Multithreading | `ExecutorService` thread pool runs one department-report task per department in parallel (`Callable`, `Future`, timeouts, cancellation) |

## 12. Security

**Handled:**
- **Authentication:** BCrypt password hashes; JWT signed with HS256 and checked for issuer and expiry; the same error for unknown email and wrong password, with equal timing.
- **Authorization and access:** role checks plus record-level access (IDOR protection); the user is reloaded from the DB on every request, so deactivation takes effect at once.
- **Mass assignment:** DTOs block clients from setting fields like role, status or employee code.
- **SQL injection:** JPA criteria and JDBC `?` parameters only; LIKE wildcards are escaped.
- **XSS:** the frontend never uses `innerHTML` for data; a strict Content-Security-Policy blocks inline scripts; CDN assets are pinned with SRI hashes.
- **File uploads:** size limit, real-content check, per-type format rules, random file names, path-traversal guard, attachment-only downloads with `nosniff`, and files removed if the DB write rolls back.
- **CSV:** formula injection is neutralised.
- **Error responses:** no stack traces or SQL details.
- **Secrets:** all secrets come from environment variables.

**Still open:**
- no login rate limiting
- the token sits in `sessionStorage` (readable by any XSS that gets past CSP)
- no refresh token or server-side logout (tokens stay valid until expiry unless the user is deactivated)
- no antivirus scan of uploads
- `ddl-auto=update` instead of versioned migrations

## 13. Screenshots

All in `docs/screenshots/` (captured from the running app with Playwright).

| | |
|---|---|
| Login | `00-login.png` |
| HR dashboard | `hr-01-dashboard.png` |
| Employee list | `hr-02-employees.png` |
| Registration validation | `hr-03-register-validation.png` |
| Registration success + temp password | `hr-04-register-success.png` |
| Employee profile, onboarding, documents, audit trail | `hr-05-employee-profile.png` |
| Departments | `hr-06-departments.png` |
| Onboarding queue + document verification queue | `hr-07-onboarding.png` |
| Reports + CSV | `hr-08-reports.png` |
| Manager: my team | `manager-01-my-team.png` |
| Manager: onboarding | `manager-02-onboarding.png` |
| Manager verifies employee information | `manager-03-verify-employee.png` |
| Employee self-service profile | `employee-01-my-profile.png` |
