# REST API Reference

Base URL: `http://localhost:8080` (local) or your deployment URL.
All `/api/**` endpoints except login need `Authorization: Bearer <token>`.
Dates are ISO `YYYY-MM-DD`; timestamps are ISO-8601.

---

## Authentication

### POST /api/auth/login (public)
```json
{ "email": "hr@example.com", "password": "Admin@12345" }
```
200:
```json
{ "token": "eyJhbGciOiJIUzI1NiJ9...", "tokenType": "Bearer", "expiresAt": "2026-12-10T11:40:00Z",
  "email": "hr@example.com", "role": "HR", "employeeId": null, "displayName": "HR Administrator",
  "mustChangePassword": false }
```
401: `{"message": "Invalid email or password"}`. The same message is returned for unknown emails, wrong passwords and disabled accounts.

### GET /api/auth/me
Returns `userId, email, role, employeeId, displayName, mustChangePassword, managedDepartmentId`.

### POST /api/auth/change-password → 204
```json
{ "currentPassword": "old", "newPassword": "NewPass123" }
```
The new password must be 8–100 characters with at least one letter and one digit. 422 if the current password is wrong.

---

## Employees

### POST /api/employees (HR) → 201
```json
{ "fullName": "Isha Kapoor", "email": "isha.kapoor@example.com", "contactNumber": "+919812345678",
  "dateOfBirth": "1999-04-12", "gender": "FEMALE", "address": "Mumbai, Maharashtra",
  "educationalQualification": "B.Sc Computer Science", "departmentId": 3,
  "designation": "Data Engineer", "dateOfJoining": "2026-12-01", "employmentType": "FULL_TIME" }
```
- `gender`: `MALE | FEMALE | OTHER | PREFER_NOT_TO_SAY`
- `employmentType`: `FULL_TIME | PART_TIME | CONTRACT | INTERN`
- `departmentId`: optional. If given, stage 4 is completed immediately.

Validation:
- name: 2–120 letters, spaces, `.` `'` `-`
- email: valid format, unique (case-insensitive)
- phone: 10–15 digits with an optional leading `+`
- date of birth: in the past
- age: at least 18 on the joining date

Response:
```json
{ "employee": { "id": 11, "employeeCode": "EMP-2026-0011", "...": "...", "onboardingPercent": 33 },
  "loginEmail": "isha.kapoor@example.com", "temporaryPassword": "3YyDZ2nKsSg0" }
```
The temporary password is shown only in this response. Errors: 400 (fieldErrors), 404 unknown department, 409 duplicate email, 422 under 18.

### GET /api/employees (HR, Manager)
Query parameters (all optional):

| Param | Example | Notes |
|---|---|---|
| `q` | `EMP-2026-0003`, `neha` | Matches name, employee code or email (case-insensitive contains) |
| `departmentId` | `2` | Ignored for managers (always their own department) |
| `status` | `ACTIVE` / `INACTIVE` | |
| `onboardingStatus` | `IN_PROGRESS` / `COMPLETED` | |
| `joinedFrom`, `joinedTo` | `2026-01-01` | Inclusive |
| `page`, `size` | `0`, `10` | `size` capped at 100 |
| `sort`, `dir` | `fullName`, `asc` | Sortable: `fullName, employeeCode, dateOfJoining, createdAt, designation, email` |

```json
{ "content": [ { "id": 3, "employeeCode": "EMP-2026-0003", "fullName": "Ananya Iyer", "email": "...",
    "departmentName": "Software Development", "designation": "QA Engineer", "dateOfJoining": "2026-11-15",
    "employmentType": "FULL_TIME", "status": "ACTIVE", "onboardingStatus": "IN_PROGRESS", "onboardingPercent": 83 } ],
  "page": 0, "size": 10, "totalElements": 11, "totalPages": 2 }
```

### GET /api/employees/{id}
HR: any employee. Manager: employees of their own department, plus themselves. Employee: only themselves. Otherwise 403.

### PUT /api/employees/{id} (HR)
Same body as POST. Every changed field is written to `employee_history`. Changing the department syncs stage 4. A department manager can't be moved to another department until a new manager is assigned (422).

### DELETE /api/employees/{id} (HR)
Soft delete: `status` becomes `INACTIVE`, the login is disabled (existing tokens stop working immediately), and the data is kept. 422 if already inactive or if the employee is a department manager.

### POST /api/employees/{id}/reactivate (HR)

### PATCH /api/employees/{id}/assignment (HR)
```json
{ "departmentId": 2, "reportingManagerId": 1 }
```
`null` fields are left unchanged. Department completes stage 4; reporting manager completes stage 5.

### PATCH /api/employees/{id}/manager-verification (Manager)
The department manager confirms that an employee's information is correct, or withdraws that confirmation. This is separate from HR's document verification and does not change onboarding stages.
```json
{ "verified": true, "note": "Details checked with employee" }
{ "verified": false }
```
- Only the manager of the employee's department may call this, and not on their own record (403 otherwise, including for HR and employees).
- The employee must be active (422).
- If any confirmed detail later changes (HR edit, employee self-edit, department or manager change), the confirmation is cleared automatically.
- Every change is recorded in the audit trail (`managerVerified` field).

Employee responses include `managerVerified`, `managerVerifiedAt`, `managerVerifiedBy` and `managerVerificationNote`.

### GET /api/employees/{id}/history (HR)
```json
[ { "id": 5, "action": "UPDATED", "fieldName": "designation", "oldValue": "Data Engineer",
    "newValue": "Senior Data Engineer", "changedBy": "hr@example.com", "changedAt": "2026-12-10T16:20:00" } ]
```
`action`: `CREATED | UPDATED | DEACTIVATED | REACTIVATED`.

### GET /api/employees/me · PATCH /api/employees/me (Employee, Manager)
```json
{ "contactNumber": "+919800000000", "address": "New address", "educationalQualification": "M.Tech" }
```

---

## Departments & managers

### POST /api/departments (HR) → 201
```json
{ "name": "Quality Assurance", "description": "QA team", "active": true }
```
409 if the name exists (case-insensitive).

### GET /api/departments
```json
[ { "id": 2, "name": "Software Development", "description": "...", "active": true,
    "employeeCount": 3, "managerId": 1, "managerName": "Neha Kulkarni" } ]
```

### PUT /api/departments/{id} (HR)

### POST /api/departments/{id}/manager (HR)
```json
{ "employeeId": 1, "title": "Engineering Manager" }
```
The employee must be active and already in this department. The previous manager is demoted to EMPLOYEE, and employees reporting to this department's manager now report to the new person.

### GET /api/managers (HR)

---

## Documents

### POST /api/employees/{id}/documents (HR, or the employee themselves) → 201
`multipart/form-data`: `type` + `file`.

| type | Allowed formats | Required for stages 2/3 |
|---|---|---|
| `RESUME` | PDF | yes |
| `EDUCATIONAL_CERTIFICATE` | PDF, PNG, JPG | yes |
| `IDENTITY_PROOF` | PDF, PNG, JPG | yes |
| `ADDRESS_PROOF` | PDF, PNG, JPG | yes |
| `PHOTOGRAPH` | PNG, JPG | yes |
| `PREVIOUS_EMPLOYMENT` | PDF, PNG, JPG | no |

- Max 5 MB (413 above the server limit).
- The real format is detected from the file's first bytes, and the extension must match it.
- When every required type has a current, non-rejected file, stage 2 completes.

```bash
curl -H "Authorization: Bearer $TOKEN" -F type=RESUME -F file=@resume.pdf \
     http://localhost:8080/api/employees/11/documents
```

### GET /api/employees/{id}/documents
Full submission history, newest first. `latest: true` marks the current file of each type.

### GET /api/documents/{docId}/download
Returns the file with `Content-Disposition: attachment` and the content type the server detected.

### PATCH /api/documents/{docId}/verification (HR)
```json
{ "status": "VERIFIED" }
{ "status": "REJECTED", "remarks": "Photo is blurred" }
```
A rejection needs `remarks` (422 otherwise). When every required type's latest file is VERIFIED, stage 3 completes. A rejection reopens stages 2/3 as needed.

### GET /api/documents/pending (HR)
Documents waiting for verification, oldest first.

---

## Onboarding

### PATCH /api/onboarding/{employeeId}/status
```json
{ "stage": "MANAGER_ASSIGNMENT", "completed": true, "remarks": "Reports to Neha" }
```
- `stage`: `REGISTRATION | DOCUMENT_SUBMISSION | DOCUMENT_VERIFICATION | DEPARTMENT_ALLOCATION | MANAGER_ASSIGNMENT | ONBOARDING_COMPLETED`
- `completed`: `true` completes the stage, `false` reopens it, omit to change remarks only.
- HR: anything. Manager: remarks only, own department, not their own record.
- 422 when completing `ONBOARDING_COMPLETED` before stages 1–5, reopening `REGISTRATION`, or changing an inactive employee.

Response (also returned by `GET /api/onboarding/{employeeId}`):
```json
{ "employeeId": 11, "employeeCode": "EMP-2026-0011", "fullName": "Isha Kapoor", "departmentName": "Data Analytics",
  "status": "IN_PROGRESS", "percentComplete": 67,
  "tasks": [ { "stage": "REGISTRATION", "order": 1, "label": "Employee Registration", "completed": true,
               "completedAt": "...", "completedBy": "hr@example.com", "remarks": null, "remarksBy": null } ] }
```

### GET /api/onboarding/pending (HR, Manager)
```json
[ { "employeeId": 8, "employeeCode": "EMP-2026-0008", "fullName": "Karan Singh", "departmentName": "Operations",
    "dateOfJoining": "2026-12-07", "percentComplete": 33,
    "pendingStages": ["Document Submission", "Document Verification", "Manager Assignment", "Onboarding Completed"] } ]
```

---

## Dashboard & reports

### GET /api/dashboard/summary (HR)
```json
{ "totalEmployees": 10, "activeEmployees": 10, "inactiveEmployees": 0, "newlyOnboarded": 4,
  "pendingOnboarding": 6, "pendingDocumentVerification": 0, "onboardingCompletionRate": 40,
  "departmentCounts": [ { "name": "Software Development", "count": 3 } ],
  "employmentTypeDistribution": [ { "name": "FULL_TIME", "count": 7 } ],
  "recentEmployees": [ "...5 EmployeeSummary objects..." ], "generatedAt": "..." }
```

### GET /api/reports/employees (HR, Manager)
Params: `departmentId, joinedFrom, joinedTo, status, q, format=json|csv`. Up to 5000 rows. Managers are limited to their own department.

### GET /api/reports/departments (HR)
Params: `format=json|csv`. Per-department totals: active, inactive, onboarding completed, onboarding in progress, documents pending verification. These are computed in parallel, one JDBC task per department.

---

## Error format
```json
{ "timestamp": "2026-12-10T10:34:50Z", "status": 422, "error": "Unprocessable Content",
  "message": "Complete these stages first: Manager Assignment", "path": "/api/onboarding/11/status", "fieldErrors": {} }
```
