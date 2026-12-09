# Matriks Akses Sesi 10 — RBAC Sistem Akuntansi

Peran berasal dari claim JWT `roles` (diterbitkan auth-service), dipetakan `JwtAuthenticationConverter` menjadi
`ROLE_*`. Perusahaan berasal dari claim `company_id` dan **selalu** dipakai untuk memfilter data.

## Peran

| Role         | Tugas                                                   | User lab (password `secret`)       |
|--------------|---------------------------------------------------------|------------------------------------|
| `ACCOUNTANT` | Membuat jurnal DRAFT, master data COA, posting jurnal   | budi (AUTOCHEM-01), andi (AUTOCHEM-02) |
| `APPROVER`   | Menyetujui jurnal **orang lain**, posting jurnal        | rina                               |
| `AUDITOR`    | Read-only: laporan, jurnal & audit trail                | sari                               |
| `ADMIN`      | Master data COA, kunci periode, audit trail             | admin                              |
| `ACCOUNTANT` + `APPROVER` | Supervisor perusahaan kecil (demo SoD)     | dedi                               |

## Matriks (status HTTP)

| Endpoint                               | ACCOUNTANT | APPROVER | AUDITOR | ADMIN | Tanpa token | Ditegakkan di |
|----------------------------------------|:----------:|:--------:|:-------:|:-----:|:-----------:|---------------|
| `GET /api/v1/accounts`                 | 200 | 200 | 200 | 200 | 401 | `SecurityConfig` (URL) |
| `POST /api/v1/accounts`                | 201 | 403 | 403 | 201 | 401 | `@PreAuthorize` |
| `GET /api/v1/journals[/{id}]`          | 200 | 200 | 200 | 200 | 401 | URL + filter `company_id` |
| `POST /api/v1/journals`                | 201 | 403 | 403 | 403 | 401 | `@PreAuthorize` |
| `POST /api/v1/journals/{id}/approve`   | 403 | 204¹ | 403 | 403 | 401 | `@PreAuthorize` + `ApprovalService` |
| `POST /api/v1/journals/{id}/post`      | 200² | 200² | 403 | 403 | 401 | `@PreAuthorize` |
| `GET /api/v1/ledger/**`                | 200 | 200 | 200 | 200 | 401 | URL + filter `company_id` |
| `GET /api/v1/reports/trial-balance`    | 200 | 200 | 200 | 200 | 401 | report-service `SecurityConfig` |
| `POST /api/v1/periods/{p}/lock`        | 403 | 403 | 403 | 200 | 401 | `@PreAuthorize` |
| `GET /api/v1/audit-logs`               | 403 | 403 | 200 | 200 | 401 | `SecurityConfig` (URL) |
| `POST /api/v1/auth/token` (HTTP Basic) | 200 | 200 | 200 | 200 | 401 | auth-service chain #1 |

¹ 403 `Segregation of Duties` bila approver adalah pembuat jurnal (contoh: dedi). ² Hanya jurnal berstatus `APPROVED`.

Aturan tambahan berbasis **data** (tidak cukup dengan role):

- **Segregation of duties** — `approved_by <> created_by`, dicek di `ApprovalService` dan dijaga lagi
  `CHECK` constraint `chk_journal_approver_not_creator` di database.
- **Anti-BOLA** — jurnal, ledger, neraca saldo, audit trail, snapshot laporan dan Idempotency-Key difilter
  `company_id` dari token. Jurnal perusahaan lain → **404** (bukan 403) agar id tidak bisa ditebak.
- **Default deny** — report-service menolak semua selain `GET /api/v1/reports/**` (`denyAll()`).

## Arti 401 vs 403

| Status | Arti | Contoh |
|--------|------|--------|
| 401 Unauthorized | Identitas tidak bisa dibuktikan (AuthN gagal) — header `WWW-Authenticate: Bearer ...` | tanpa token, signature salah, `alg: none`, `iss`/`aud` lain, kedaluwarsa |
| 403 Forbidden | Identitas jelas, tetapi tidak boleh (AuthZ gagal) | auditor membuat jurnal, pembuat menyetujui jurnalnya sendiri |
| 404 Not Found | Data bukan milik perusahaan user (atau memang tidak ada) | budi membuka jurnal AUTOCHEM-02 |

## Bukti

- Unit/slice: `journal-service/.../security/AccessMatrixTest.java` — satu test per sel (45 test, `jwt()` dari spring-security-test).
- Validasi token: `JwtValidationTest` (signature, payload diubah, `alg: none`, iss, aud, exp, nbf).
- End-to-end PostgreSQL: `SecurityScenarioIntegrationTest` (BOLA, SoD, audit trail, kunci periode, token kedaluwarsa).
- Lewat gateway: `./scenario-test.sh` → [sesi10-test-result.md](sesi10-test-result.md) (matriks dengan status aktual).
