# belajar-sesi10

Belajar Sesi 10 - Spring Boot Java Training: **Spring Security, JWT, RBAC & OWASP Basics**.

Melanjutkan deliverable Sesi 9 (gateway + Eureka + Config Server + auth/journal/report-service). Sesi ini
menambahkan: auth-service sebagai penerbit **JWT RS256**, journal-service & report-service sebagai
**OAuth2 Resource Server** (validasi signature, issuer, audience, expiry), **RBAC** accountant/approver/auditor/admin
dengan `@PreAuthorize`, **segregation of duties** (pembuat jurnal ≠ penyetuju), perbaikan **Broken Object Level
Authorization** (filter `company_id`), audit trail, token relay, serta bukti 401/403.

- Hasil uji end-to-end (deliverable): **[docs/sesi10-test-result.md](docs/sesi10-test-result.md)**
- Matriks akses: **[docs/access-matrix.md](docs/access-matrix.md)**
- Arsitektur & keputusan desain: [docs/architecture.md](docs/architecture.md) (bagian 10: alur token, MFA/SSO OIDC, OWASP)
- Kontrak API: [`auth-service/openapi.yml`](auth-service/openapi.yml), [`journal-service/openapi.yml`](journal-service/openapi.yml),
  [`report-service/openapi.yml`](report-service/openapi.yml)

## Stack

| Komponen     | Versi                                                                  |
|--------------|------------------------------------------------------------------------|
| Java         | 25                                                                     |
| Spring Boot  | 4.2.0 (Spring Security 7, `spring-boot-starter-security-oauth2-resource-server`) |
| Spring Cloud | 2026.0.0 (Gateway Server WebFlux, OpenFeign, CircuitBreaker)           |
| JWT          | Nimbus JOSE (`NimbusJwtEncoder` / `NimbusJwtDecoder`), RS256 2048-bit  |
| PostgreSQL   | 19 (`postgres:19-alpine3.24`), Flyway per service                      |

## Struktur

```
belajar-sesi10/
├── config-repo/            konfigurasi terpusat (Config Server, profile native)
├── config-server/  :8888   eureka-server/ :8761
├── gateway/        :8080   route Java DSL, correlation ID, resilience, X-Forwarded-* (trusted-proxies)
├── auth-service/   :8081   user & role (auth_db) + penerbit JWT: JwtKeyConfig, TokenService, TokenController
├── journal-service/:8082   resource server: SecurityConfig, JwtResourceServerConfig, ApprovalService (SoD),
│                           CurrentUser (company_id), PeriodController (lock), audit_log
├── report-service/ :8083   resource server + token relay (OpenFeign & RestClient), snapshot per company_id
├── generate-keys.sh        Step 1: pasangan kunci RSA (private.pem tidak di-commit)
├── scenario-test.sh        Step 10: bukti 401/403/204, matriks akses, BOLA -> docs/sesi10-test-result.md
└── start-all.sh / stop-all.sh
```

## Peta materi → kode

| Step | Materi                                   | Lokasi                                                                                     |
|------|------------------------------------------|--------------------------------------------------------------------------------------------|
| 1    | Dependency & kunci RSA                   | `*/pom.xml` (`spring-boot-starter-security-oauth2-resource-server`), `generate-keys.sh`    |
| 2    | Properti JWT                             | `auth-service/.../jwt/JwtProperties.java`, blok `jwt:` di `*/src/main/resources/application.yml` |
| 3    | JwtEncoder & JwtDecoder                  | `auth-service/.../jwt/JwtKeyConfig.java`                                                   |
| 4    | TokenService (claims)                    | `auth-service/.../jwt/TokenService.java`, `UserProfileRepository.java` (company_id)       |
| 5    | Endpoint `/auth/token` & security        | `auth-service/.../config/AuthSecurityConfig.java` (2 chain), `web/TokenController.java`    |
| 6    | Ambil & baca token                       | `scenario-test.sh` bagian 1                                                                |
| 7    | Validasi di journal-service              | `journal-service/.../config/JwtResourceServerConfig.java` (signature, iss, aud, exp)       |
| 8    | Role dari claim & aturan akses           | `journal-service/.../config/SecurityConfig.java` (`JwtAuthenticationConverter`, `@EnableMethodSecurity`) |
| 9    | Use case approve jurnal                  | `JournalController#approve` (`@PreAuthorize("hasRole('APPROVER')")`), `ApprovalService`   |
| 10   | Uji end-to-end                           | `scenario-test.sh`, `AccessMatrixTest`, `SecurityScenarioIntegrationTest`                  |
| –    | Bukti 401/403 dengan test                | `journal-service/.../security/AccessMatrixTest.java` (`jwt()` spring-security-test)        |
| –    | Memperbaiki Broken Access Control (BOLA) | `JournalEntryRepository#findWithLinesByIdAndCompanyId`, `JournalService#get` (404, bukan 403) |
| –    | OWASP A05/A09                            | `ProblemSecurityHandlers` (401/403 ProblemDetail), `audit/AuditLogRepository`, `trusted-proxies` |

## User lab

Password semua user: `secret` (hash BCrypt di migrasi auth-service, **hanya untuk lab**).

| User  | Role                  | company_id  | Untuk demo                                   |
|-------|-----------------------|-------------|----------------------------------------------|
| budi  | ACCOUNTANT            | AUTOCHEM-01 | membuat & memposting jurnal                  |
| rina  | APPROVER              | AUTOCHEM-01 | menyetujui jurnal orang lain                 |
| sari  | AUDITOR               | AUTOCHEM-01 | read-only: laporan & audit trail             |
| admin | ADMIN                 | AUTOCHEM-01 | master COA & kunci periode                   |
| dedi  | ACCOUNTANT + APPROVER | AUTOCHEM-01 | segregation of duties (tidak boleh approve jurnalnya sendiri) |
| andi  | ACCOUNTANT            | AUTOCHEM-02 | BOLA (perusahaan lain)                       |

## Endpoint baru / berubah (via gateway `http://localhost:8080`)

| Method | Path                                  | Role                     | Keterangan                                         |
|--------|---------------------------------------|--------------------------|----------------------------------------------------|
| POST   | `/api/v1/auth/token`                  | HTTP Basic               | Tukar kredensial dengan JWT RS256 (15 menit)       |
| GET    | `/api/v1/auth/me`                     | Bearer                   | Username & role dari token                         |
| POST   | `/api/v1/journals/{id}/approve`       | APPROVER                 | DRAFT → APPROVED (204); pembuat sendiri → 403      |
| POST   | `/api/v1/journals/{id}/post`          | ACCOUNTANT, APPROVER     | Kini hanya untuk jurnal APPROVED                    |
| GET    | `/api/v1/periods/{code}`              | peran akuntansi          | Status periode                                      |
| POST   | `/api/v1/periods/{code}/lock`         | ADMIN                    | Tutup buku (idempoten)                              |
| GET    | `/api/v1/audit-logs?limit=`           | AUDITOR, ADMIN           | Audit trail perusahaan user                         |

Semua `/api/v1/**` lain wajib Bearer token; matriks lengkap di [docs/access-matrix.md](docs/access-matrix.md).

## Flyway

Format nama migrasi: **`Vx_DDMMYYYY_HHMM__description.sql`** (Flyway membaca versi `x.DDMMYYYY.HHMM`).

| Service         | Migrasi                                                                                           |
|-----------------|---------------------------------------------------------------------------------------------------|
| auth-service    | `V1_08122026_0402__create_users.sql`, `V2_08122026_0403__seed_users.sql`, **`V3_10122026_0502__create_user_profile_and_seed_roles.sql`**, **`V4_10122026_0506__seed_dual_role_supervisor.sql`** |
| journal-service | `V1_08122026_0404__create_journal_schema.sql`, `V2_08122026_0405__seed_lab_data.sql`, `V3_08122026_0406__create_idempotency_key.sql`, **`V4_10122026_0506__add_journal_ownership_approval_and_audit_log.sql`** |
| report-service  | `V1_08122026_0407__create_trial_balance_snapshot.sql`, **`V2_10122026_0512__add_company_to_trial_balance_snapshot.sql`** |

Migrasi Sesi 10 (tebal) hanya menambah: kolom `company_id`/`created_by`/`approved_by`, status `APPROVED`,
`CHECK` constraint segregation of duties, tabel `user_profile` & `audit_log`. Migrasi lama tidak diubah.

## Menjalankan

```bash
./start-all.sh                          # buat kunci RSA bila belum ada, build, PostgreSQL (docker), semua service
POSTGRES_PORT=55432 ./start-all.sh      # bila port 5432 sudah dipakai PostgreSQL lokal
./scenario-test.sh                      # Step 10 -> docs/sesi10-test-result.md
./stop-all.sh [--db]
./generate-keys.sh --force              # rotasi kunci (token lama langsung 401), lalu ./start-all.sh --build
```

> **Swagger UI & CORS:** Swagger UI tersedia di gateway (`http://localhost:8080/swagger-ui`) dan di tiap service
> (`:8081`–`:8083/swagger-ui`). Server default kontrak relatif (`/`), jadi "Try it out" memanggil host halaman itu
> sendiri (same-origin) — termasuk saat dibuka lewat IP LAN, mis. `http://192.168.1.7:8080/swagger-ui`.
> Frontend di origin lain (mis. `:3000`) melewati CORS gateway: default dev `http://localhost:[*]` dan
> `http://127.0.0.1:[*]`; untuk produksi/LAN atur `GATEWAY_CORS_ORIGINS=https://app.example.id,http://192.168.1.*:[*]`.

> Sudah pernah menjalankan stack Sesi 9? Volume PostgreSQL Sesi 10 terpisah (`autochem-postgres-sesi10`), jadi
> migrasi berjalan dari awal.

Contoh manual (slide Step 10):

```bash
GW=http://localhost:8080/api/v1
TOKEN_BUDI=$(curl -s -u budi:secret -X POST $GW/auth/token | jq -r .accessToken)   # ACCOUNTANT
TOKEN_RINA=$(curl -s -u rina:secret -X POST $GW/auth/token | jq -r .accessToken)   # APPROVER
TOKEN_SARI=$(curl -s -u sari:secret -X POST $GW/auth/token | jq -r .accessToken)   # AUDITOR

echo "$TOKEN_BUDI" | cut -d. -f2 | base64 -d 2>/dev/null | jq   # payload hanya di-encode, BUKAN dienkripsi

curl -i $GW/journals/1                                             # 401 tanpa token
curl -i -H "Authorization: Bearer $TOKEN_SARI" $GW/journals/1      # 200 auditor boleh baca
curl -i -X POST -H "Authorization: Bearer $TOKEN_SARI" -H 'Content-Type: application/json' \
     -d @jurnal.json $GW/journals                                  # 403
ID=$(curl -s -X POST -H "Authorization: Bearer $TOKEN_BUDI" -H 'Content-Type: application/json' \
     -d @jurnal.json $GW/journals | jq .id)                        # 201
curl -i -X POST -H "Authorization: Bearer $TOKEN_BUDI" $GW/journals/$ID/approve   # 403
curl -i -X POST -H "Authorization: Bearer $TOKEN_RINA" $GW/journals/$ID/approve   # 204
curl -s -X POST -H "Authorization: Bearer $TOKEN_BUDI" $GW/journals/$ID/post      # 200 POSTED
```

`jurnal.json` (tanggal harus dalam 7 hari terakhir & periode OPEN):

```json
{"entryDate":"2026-12-10","description":"Sewa genset","lines":[
  {"accountCode":"6201","debit":1500000},{"accountCode":"1101","credit":1500000}]}
```

## Test

```bash
./mvnw verify      # unit + integration (Testcontainers PostgreSQL, dilewati bila Docker tidak ada)
```

Test tidak membutuhkan `./generate-keys.sh`: kunci RSA dibuat saat runtime (`TestKeys`, `TestTokens`).

| Module          | Test utama Sesi 10                                                                               |
|-----------------|--------------------------------------------------------------------------------------------------|
| auth-service    | `TokenServiceTest` (claims, RS256 + kid), `AuthControllerTest` (Basic hanya di /token), `AuthServiceIntegrationTest` (Basic → JWT → /me, token diubah → 401) |
| journal-service | `AccessMatrixTest` (45 sel matriks 401/403), `JwtValidationTest` (signature, alg none, iss, aud, exp, nbf), `SecurityScenarioIntegrationTest` (BOLA, SoD, audit trail, lock periode), `JournalServiceIntegrationTest` (alur DRAFT → APPROVED → POSTED + idempotency) |
| report-service  | `ReportServiceIntegrationTest` (token relay Feign & RestClient, 401/403, snapshot per company, 403 downstream tidak membuka circuit) |

Hasil terakhir di `main`:

| Module          | Test | Status |
|-----------------|-----:|--------|
| config-server   | 1    | ✅     |
| eureka-server   | 1    | ✅     |
| auth-service    | 14   | ✅     |
| journal-service | 82   | ✅     |
| report-service  | 24   | ✅     |
| gateway         | 21   | ✅     |
| **Total**       | **143** | ✅  |

Skenario end-to-end `./scenario-test.sh`: **73 lulus, 0 gagal** (detail di [docs/sesi10-test-result.md](docs/sesi10-test-result.md)).

> **Tips:** jalankan `./mvnw clean verify` setelah pindah commit/branch, supaya `target/classes/db/migration` tidak
> menyimpan migrasi lama.

## Riwayat commit

Satu commit per task, masing-masing terhubung ke GitHub issue (format `#<issue> | @<user> | type(scope): pesan <emoji>`).

| Issue | Task                                                                                   |
|-------|----------------------------------------------------------------------------------------|
| #1    | chore(project): setup multi-module Spring Cloud dari deliverable Sesi 9                |
| #2    | feat(auth): auth-service menerbitkan JWT RS256 lewat `POST /api/v1/auth/token`         |
| #3    | feat(journal): resource server JWT, RBAC, approve jurnal (SoD) & anti-BOLA             |
| #4    | feat(report): resource server JWT + token relay & snapshot per company                 |
| #5    | test(security): matriks akses 401/403, validasi token & regresi BOLA/SoD               |
| #8    | fix(gateway): `WWW-Authenticate` tidak lagi membocorkan IP/port internal service       |
| #6    | test(e2e): start-all generate kunci RSA + scenario-test Sesi 10                        |
| #9    | fix(scripts): uji "signature diubah satu karakter" tidak lagi flaky                  |
| #7    | docs(readme): dokumentasi Sesi 10                                                      |
