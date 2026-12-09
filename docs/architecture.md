# Arsitektur Sesi 8–10 — Microservice Boundaries, Gateway, Resilience & Security

## 1. Kenapa dipisah? (Modular Monolith vs Microservices)

| Aspek          | Modular Monolith        | Microservices                                  |
|----------------|-------------------------|------------------------------------------------|
| Deploy         | Satu artefak            | Per service, independen                        |
| Transaksi      | ACID lokal, sederhana   | Lintas service: saga / eventual consistency    |
| Operasional    | Ringan                  | Gateway, discovery, tracing, banyak pipeline   |
| Skala tim      | 1–2 tim                 | Banyak tim dengan ownership jelas              |
| Kapan dipilih  | Domain masih berubah    | Beban/ritme rilis tiap domain sangat berbeda   |

Indikator pemisahan pada aplikasi akuntansi ini:

- **Auth** dipisah karena **isolasi keamanan** (credential tidak ikut ter-deploy bersama logika bisnis).
- **Reporting** dipisah karena **kebutuhan scaling berbeda** (query laporan berat, read-mostly).
- **Journal** adalah inti domain (kode Sesi 2–7) dan menjadi **sumber kebenaran** data akuntansi.

## 2. Diagram Service Boundary + Spring Cloud

```mermaid
flowchart LR
    client["Client<br/>Web / Postman"]

    subgraph infra["Infrastruktur Spring Cloud"]
        config["Config Server :8888<br/>(config-repo)"]
        eureka["Eureka Server :8761<br/>registry + dashboard"]
    end

    gateway["API Gateway :8080<br/>Spring Cloud Gateway"]

    subgraph auth_ctx["Bounded context: Auth"]
        auth["auth-service :8081<br/>user, role, login (/me)"]
        auth_db[("auth_db<br/>users, authorities")]
    end

    subgraph journal_ctx["Bounded context: Journal"]
        journal["journal-service :8082 / :8092<br/>COA, jurnal, posting, GL"]
        journal_db[("journal_db<br/>account, period, journal_entry,<br/>journal_line, ledger_entry")]
    end

    subgraph report_ctx["Bounded context: Reporting"]
        report["report-service :8083<br/>trial balance"]
        report_db[("report_db<br/>trial_balance_snapshot<br/>(read model)")]
    end

    client --> gateway
    gateway -- "lb://auth-service<br/>/api/v1/auth/**" --> auth
    gateway -- "lb://journal-service<br/>/api/v1/accounts|journals|ledger/**" --> journal
    gateway -- "lb://report-service<br/>/api/v1/reports/**" --> report
    report -. "http://journal-service<br/>@LoadBalanced RestClient" .-> journal

    auth --- auth_db
    journal --- journal_db
    report --- report_db

    auth & journal & report & gateway -. "register / discover" .-> eureka
    auth & journal & report & gateway -. "ambil konfigurasi saat start" .-> config
```

Aturan yang ditegakkan:

- **Database per service**: tiga database terpisah (`auth_db`, `journal_db`, `report_db`), masing-masing punya user
  sendiri dan migrasi Flyway sendiri. Tidak ada service yang membaca database service lain.
- **Nama logis**: `spring.application.name` = nama file di `config-repo` = ID di Eureka = host di `lb://` dan
  `http://journal-service`.
- **Satu pintu masuk**: client hanya memanggil gateway `:8080`.

## 3. Bounded Context & Kepemilikan Data

| Service           | Memiliki data                                                     | API yang disediakan                                   | Konsumen                 |
|-------------------|-------------------------------------------------------------------|-------------------------------------------------------|--------------------------|
| `auth-service`    | `users`, `authorities` (user, role, credential BCrypt)            | `GET /api/v1/auth/me`                                 | Gateway, semua service   |
| `journal-service` | `account`, `period`, `journal_entry`, `journal_line`, `ledger_entry` | COA, jurnal, posting, `GET /api/v1/ledger/trial-balance` | report-service, frontend |
| `report-service`  | `trial_balance_snapshot` (+ `_line`) — **salinan** saldo (read model) | `GET /api/v1/reports/trial-balance`                   | frontend, auditor        |
| `gateway`         | — (hanya routing)                                                 | semua path di atas                                    | client                   |

**Sumber kebenaran** saldo adalah `ledger_entry` di journal-service. `report-service` hanya menyimpan salinan untuk
dibaca dan selalu menandai asal data (`source: LIVE | SNAPSHOT`) serta waktu update terakhir (`lastUpdatedAt`).

## 4. Kontrak API (Contract-First)

Kontrak ditulis dan di-review **sebelum** implementasi, disimpan di repository masing-masing service, dan disajikan
oleh service itu sendiri (Swagger UI menampilkan kontrak, bukan hasil generate dari kode):

| Service         | File kontrak                                           | Saat service berjalan                         |
|-----------------|--------------------------------------------------------|-----------------------------------------------|
| auth-service    | [`auth-service/openapi.yml`](../auth-service/openapi.yml)       | http://localhost:8081/swagger-ui.html         |
| journal-service | [`journal-service/openapi.yml`](../journal-service/openapi.yml) | http://localhost:8082/swagger-ui.html         |
| report-service  | [`report-service/openapi.yml`](../report-service/openapi.yml)   | http://localhost:8083/swagger-ui.html         |

Prinsip kontrak:

- **DTO terpisah dari entity** — entity JPA tidak pernah dikirim ke client.
- **Versioning lewat path** — perubahan breaking dibuat di `/api/v2`, `/api/v1` tidak dirusak.
- **Konsumen memodelkan kontrak sendiri** — `report-service` punya `JournalTrialBalance` sendiri (bukan shared
  library DTO) dan mengabaikan field yang tidak dikenal, sehingga journal-service bebas menambah field.
- **Error standar** — `application/problem+json` (RFC 9457): 400 validasi, 404 tidak ditemukan, 422 aturan bisnis,
  503 dependency tidak tersedia.

## 5. Keamanan: dari HTTP Basic (Sesi 8–9) ke JWT RS256 (Sesi 10)

Sesi 8–9 memakai HTTP Basic (kredensial di setiap request, tanpa expiry/SSO/MFA). Sejak Sesi 10 HTTP Basic
**hanya** dipakai di `POST /api/v1/auth/token` untuk menukar kredensial dengan JWT; semua endpoint lain
menerima `Authorization: Bearer <JWT>`. Detail di bagian 10.

## 6. Risiko Distributed Transaction

| Risiko                         | Wujud di sistem ini                                                                              | Mitigasi                                                                     |
|--------------------------------|--------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------|
| Tidak ada ACID lintas service  | Posting di journal-service sukses, salinan di report-service belum ter-update                     | Transactional outbox + event (Sesi 13), consumer idempotent                  |
| Duplikasi data                 | `trial_balance_snapshot` adalah salinan dari `ledger_entry`                                        | Sumber kebenaran jelas (journal-service), upsert idempoten per `asOf`        |
| Eventual consistency           | Saat journal-service mati, laporan menyajikan `source: SNAPSHOT` dengan `lastUpdatedAt` lama        | Tampilkan waktu update terakhir ke user; rekonsiliasi berkala                |
| Registry basi                  | Instance yang baru mati masih dipilih load balancer ±30–60 detik → sebagian request gagal          | Retry, circuit breaker, timeout (Resilience4j — Sesi 9)                       |

**Hindari**: two-phase commit lintas service dan query langsung ke database service lain.

Di dalam satu service, transaksi tetap ACID: posting jurnal (`status = POSTED` + insert `ledger_entry`) terjadi dalam
satu transaksi lokal journal-service.

## 7. Strategi Migrasi PHP → Java (Strangler Fig)

```mermaid
flowchart LR
    c[Client] --> r["Router<br/>(Nginx / Gateway)"]
    r -- "route yang sudah dimigrasi<br/>/api/v1/accounts, /journals, ..." --> s["Spring Boot services"]
    r -- "route lainnya" --> l["Laravel (legacy)"]
```

1. Pasang router di depan kedua aplikasi — di proyek ini perannya diambil `gateway`.
2. Pilih fitur dengan batas jelas (mis. COA & jurnal), bangun ulang di Spring.
3. Arahkan route fitur tersebut ke Spring; sisanya tetap ke Laravel (tambahkan route `uri: http://laravel-host`).
4. Ulangi sampai Laravel tidak menerima traffic. Sepakati kepemilikan tabel saat transisi dan siapkan rollback per route.

## 8. Spring Cloud vs Kubernetes

| Kebutuhan            | Spring Cloud (dipakai di sini)        | Alternatif di Kubernetes                  |
|----------------------|---------------------------------------|-------------------------------------------|
| Service discovery    | Netflix Eureka                        | Service DNS (`journal-service.default.svc`) |
| Konfigurasi terpusat | Spring Cloud Config Server            | ConfigMap & Secret                        |
| API gateway          | Spring Cloud Gateway                  | Ingress / Gateway API                     |
| Load balancing       | Spring Cloud LoadBalancer (`lb://`)   | kube-proxy (Service)                      |
| HTTP antar service   | RestClient `@LoadBalanced` (OpenFeign: Sesi 9) | sama                             |

## 9. Sesi 9 — Gateway, OpenFeign, Resilience & Idempotency

```mermaid
sequenceDiagram
    participant C as Client
    participant G as Gateway :8080
    participant R as report-service
    participant J as journal-service
    C->>G: GET /api/v1/reports/trial-balance (X-Correlation-Id opsional)
    Note over G: CorrelationIdGlobalFilter (buat/terima ID)<br/>CircuitBreaker(reportCB) → Retry(GET, koneksi gagal/502)<br/>SecureHeaders, RequestSize, CORS
    G->>R: lb://report-service + X-Correlation-Id
    Note over R: CorrelationIdFilter → MDC<br/>OpenFeign JournalClient (CB + fallbackFactory)
    R->>J: lb://journal-service + X-Correlation-Id + Authorization
    J-->>R: 200 / 4xx (→ JournalErrorDecoder) / gagal (→ fallback)
    R-->>G: 200 LIVE / 200 SNAPSHOT / 503 ProblemDetail
    G-->>C: respons + X-Correlation-Id (fallback 503 bila report-service mati/circuit OPEN)
```

| Lapisan         | Timeout                         | Retry                                  | Circuit breaker                     | Fallback                                 |
|-----------------|---------------------------------|----------------------------------------|-------------------------------------|------------------------------------------|
| Gateway         | connect 2s, response 5s, TL 4s  | GET saja, 2x, koneksi gagal/502        | `authCB`, `journalCB`, `reportCB`   | `forward:/fallback/{service}` → 503      |
| report → journal (Feign) | connect 2s, read 3s    | tidak (Feign)                          | per method (`JournalClient...`)     | snapshot read model, atau 503            |
| report → journal (HTTP Service Client) | connect 2s, read 5s | `@Retry(journal)` 3x / 300ms   | `@CircuitBreaker(journal)`          | 503 "Data buku besar sementara tidak tersedia" |

**Idempotency posting** (journal-service): `INSERT INTO idempotency_key ... ON CONFLICT DO NOTHING` di transaksi yang
sama dengan posting + ledger. Request paralel dengan key sama menunggu row lock transaksi pertama, lalu menerima
respons tersimpan (`Idempotent-Replayed: true`). Aksi gagal → rollback termasuk klaim key → client boleh mengulang.
POST tidak pernah di-retry otomatis oleh gateway; client yang me-retry wajib mengirim `Idempotency-Key`.

## 10. Sesi 10 — Spring Security, JWT, RBAC & OWASP

### Alur token

```
Client ──(1) POST /api/v1/auth/token  -u budi:secret──> gateway :8080 ──> auth-service :8081
       <─(2) {accessToken: JWT RS256, tokenType: Bearer, expiresIn: 900}─   (private.pem: menandatangani)
Client ──(3) GET /api/v1/journals  Authorization: Bearer JWT──> gateway ──(4) teruskan + X-Forwarded-*──>
                                                                journal-service :8082 (public.pem saja)
                                                                (5) verifikasi signature, iss, aud, exp/nbf
                                                                    roles -> ROLE_*, company_id -> filter data
       <─(6) 200 data jurnal (atau 401/403/404)─
report-service :8083 ──(token relay: JWT user yang sama)──> journal-service
```

| Claim | Contoh | Dipakai untuk |
|-------|--------|---------------|
| `iss` | `https://auth.autochem.id` | `JwtValidators.createDefaultWithIssuer` — token penerbit lain ditolak |
| `sub` | `budi` | `created_by`, `approved_by`, audit trail |
| `aud` | `accounting-api` | `JwtClaimValidator` — token untuk aplikasi lain ditolak |
| `exp`/`iat`/`nbf` | iat + 15 menit | token akses berumur pendek |
| `jti` | UUID | identitas token (denylist darurat, audit) |
| `roles` | `["ACCOUNTANT"]` | `JwtAuthenticationConverter` → `ROLE_ACCOUNTANT` → `@PreAuthorize` |
| `company_id` | `AUTOCHEM-01` | filter data per perusahaan (anti-BOLA) |

### Keputusan desain

- **RS256, bukan HS256.** Private key hanya di auth-service; journal/report-service hanya memegang public key,
  sehingga service yang bocor tidak bisa membuat token. `kid` di header memudahkan rotasi kunci
  (`./generate-keys.sh --force`). `NimbusJwtDecoder.withPublicKey` hanya menerima RS256 (`alg: none` ditolak).
- **Kunci tidak di-commit.** `./generate-keys.sh` membuat `src/main/resources/keys/*.pem` (di `.gitignore`),
  dipanggil otomatis oleh `start-all.sh`. Produksi: `JWT_PRIVATE_KEY=file:/run/secrets/...` dari secret manager.
  Test membuat pasangan kunci saat runtime (`TestKeys`, `TestTokens`) sehingga CI tidak butuh file kunci.
- **Dua filter chain di auth-service.** Chain `/api/v1/auth/token` hanya HTTP Basic: token curian tidak bisa
  dipakai menerbitkan token baru. Chain lain: resource server JWT.
- **Role di URL + method.** GET (baca) diatur di `SecurityFilterChain`; aksi tulis dengan `@PreAuthorize`
  (`@EnableMethodSecurity`) dekat dengan use case-nya.
- **Aturan berbasis data di service.** Pembuat ≠ penyetuju (`ApprovalService`, plus `CHECK` constraint), jurnal
  harus `APPROVED` sebelum `POSTED`. Pelanggaran SoD = 403 `Segregation of Duties`.
- **Anti-BOLA.** `findWithLinesByIdAndCompanyId` menggantikan `findById`; data perusahaan lain → 404 (bukan 403)
  agar id tidak bisa ditebak. Berlaku juga untuk ledger, neraca saldo, audit trail, snapshot report-service, dan
  scope Idempotency-Key (key yang sama dari perusahaan lain → 409, bukan replay jurnal kita).
- **Token relay.** report-service meneruskan JWT user (dari `SecurityContext`, bukan header mentah) lewat OpenFeign
  `RequestInterceptor` dan `RestClient` interceptor, sehingga journal-service menegakkan role & company yang sama.
- **Error contract sama.** 401/403 dari filter Spring Security juga berupa ProblemDetail + `correlationId`
  (`ProblemSecurityHandlers`), detail dibuat umum (alasan teknis hanya di log).
- **Header forwarding.** Gateway mengirim `X-Forwarded-*` (`trusted-proxies`) dan service memakai
  `server.forward-headers-strategy=framework`, sehingga `WWW-Authenticate: Bearer resource_metadata=...` memakai
  host gateway, bukan IP/port internal.

### MFA / SSO dengan OIDC (guided)

Lab memakai auth-service sendiri sebagai penerbit token. Untuk SSO + MFA, penerbit diganti Identity Provider OIDC
(Keycloak, Azure AD, Google): IdP memverifikasi password + faktor kedua (TOTP/WebAuthn, wajib untuk APPROVER &
ADMIN), lalu menerbitkan access token. Resource server **tidak berubah** selain sumber kunci:

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: https://sso.example.id/realms/finance   # signature via JWKS issuer
          audiences: accounting-api                           # tolak token untuk aplikasi lain
```

Mapping claim `roles` (realm/client role Keycloak) dan `company_id` (user attribute + protocol mapper) tetap
sama, sehingga `@PreAuthorize`, SoD, dan filter anti-BOLA bekerja tanpa perubahan. Aplikasi web/mobile memakai
Authorization Code + PKCE; aplikasi tidak pernah menyimpan password.

### OWASP Top 10 di proyek ini

| Risiko | Penerapan |
|--------|-----------|
| A01 Broken Access Control | `@PreAuthorize`, filter `company_id` (404), SoD, default deny di report-service |
| A02 Cryptographic Failures | RS256 2048-bit, password BCrypt, private key tidak di-commit |
| A03 Injection | JPA/JdbcClient parameter binding (`:param`), tidak ada SQL concat |
| A04 Insecure Design | Workflow DRAFT → APPROVED → POSTED, segregation of duties |
| A05 Security Misconfiguration | Stateless + CSRF off hanya untuk API header, actuator terbatas, detail error umum, tidak bocor host internal |
| A07 Identification & Auth Failures | Token 15 menit, iss/aud/exp/nbf divalidasi, Bearer tidak bisa memperpanjang token |
| A09 Logging & Monitoring | Tabel `audit_log` (JOURNAL_CREATED/APPROVED/POSTED, ACCOUNT_CREATED, PERIOD_LOCKED), log 401/403 + correlation ID |

