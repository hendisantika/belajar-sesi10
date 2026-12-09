# Hasil Uji Sesi 10 — Spring Security, JWT, RBAC & OWASP

Dijalankan: 10-12-2026 05:23:29 WIB lewat `./scenario-test.sh` terhadap stack lokal
(`./start-all.sh`: config-server, eureka, auth/journal/report-service, gateway, PostgreSQL).
Semua request lewat gateway `http://localhost:8080`. User lab (password `secret`):

| User  | Role                  | company_id  |
|-------|-----------------------|-------------|
| budi  | ACCOUNTANT            | AUTOCHEM-01 |
| rina  | APPROVER              | AUTOCHEM-01 |
| sari  | AUDITOR               | AUTOCHEM-01 |
| admin | ADMIN                 | AUTOCHEM-01 |
| dedi  | ACCOUNTANT + APPROVER | AUTOCHEM-01 |
| andi  | ACCOUNTANT            | AUTOCHEM-02 |

## 1. Mendapatkan & membaca token (Step 6)

```json
$ curl -s -u budi:secret -X POST http://localhost:8080/api/v1/auth/token | jq
{
  "accessToken": "eyJraWQiOiJhdXRvY2hlbS1rZXktMSIsImFsZyI6IlJTMjU2In0.eyJzdWIi...",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

Payload (bagian ke-2) hanya di-encode Base64URL, BUKAN dienkripsi — siapa pun bisa membacanya:
```json
$ echo "$TOKEN" | cut -d. -f2 | base64 -d | jq
{
  "sub": "budi",
  "aud": "accounting-api",
  "nbf": 1796855009,
  "company_id": "AUTOCHEM-01",
  "roles": [
    "ACCOUNTANT"
  ],
  "iss": "https://auth.autochem.id",
  "exp": 1796855909,
  "iat": 1796855009,
  "jti": "b91a5881-f4f9-4ca2-ab75-4e4f5750c476"
}
```
- ✅ Token RS256 dengan kid: `{"kid":"autochem-key-1","alg":"RS256"}`
- ✅ `expiresIn` 900 detik (15 menit), `tokenType` Bearer
- ✅ Claim iss, sub, aud, exp, iat, jti, roles, company_id lengkap
- ✅ exp - iat = 900 detik
- ✅ Password salah -> 401 (dapat: 401)
- ✅ Bearer token tidak bisa dipakai menerbitkan token baru di /auth/token -> 401 (dapat: 401)
- ✅ GET /auth/me dengan Bearer -> 200 {"username":"rina","roles":["ROLE_APPROVER"]}

## 2. Uji end-to-end lewat gateway (Step 10)

```bash
GW=http://localhost:8080/api/v1
curl -i $GW/journals/1                                              # 401
  WWW-Authenticate: Bearer resource_metadata="http://localhost:8080/.well-known/oauth-protected-resource"
  {"detail":"Token tidak ada, tidak valid, atau sudah kedaluwarsa","status":401,"title":"Unauthorized","correlationId":"53e5a4ef-6985-4f95-b654-e107a751dce4"}
curl -i -H "Authorization: Bearer $TOKEN_SARI" $GW/journals/1      # 200 auditor boleh baca
curl -i -X POST -H "Authorization: Bearer $TOKEN_SARI" ... $GW/journals   # 403
  {"detail":"Peran Anda tidak diizinkan melakukan aksi ini","status":403,"title":"Forbidden","correlationId":"e164febc-df02-44b0-8b50-1a68b4674bde"}
curl -s -X POST -H "Authorization: Bearer $TOKEN_BUDI" ... $GW/journals   # 201 (id 17)
curl -i -X POST -H "Authorization: Bearer $TOKEN_BUDI" $GW/journals/17/approve   # 403
curl -i -X POST -H "Authorization: Bearer $TOKEN_RINA" $GW/journals/17/approve   # 204
curl -s -X POST -H "Authorization: Bearer $TOKEN_BUDI" $GW/journals/17/post      # 200
  {"entryNo":"JV-2026-0017","status":"POSTED","createdBy":"budi","approvedBy":"rina"}
```
- ✅ Tanpa token -> 401 + `WWW-Authenticate: Bearer` + ProblemDetail
- ✅ WWW-Authenticate tidak membocorkan host/port internal service (OWASP A05)
- ✅ AUDITOR (sari) baca jurnal -> 200
- ✅ AUDITOR (sari) buat jurnal -> 403
- ✅ ACCOUNTANT (budi) buat jurnal -> 201
- ✅ ACCOUNTANT (budi) approve -> 403 (role salah)
- ✅ APPROVER lain (rina) approve -> 204
- ✅ Jurnal APPROVED diposting -> 200, createdBy budi & approvedBy rina

## 3. Matriks akses role (bukti 401/403)

Nilai = status HTTP yang **didapat**; ✅ = sesuai yang diharapkan (dalam kurung bila berbeda).

| Endpoint | ACCOUNTANT | APPROVER | AUDITOR | ADMIN | Tanpa token |
|---|---|---|---|---|---|
| `GET /api/v1/accounts` | 200 ✅ | 200 ✅ | 200 ✅ | 200 ✅ | 401 ✅ |
| `POST /api/v1/accounts` | 201 ✅ | 403 ✅ | 403 ✅ | 201 ✅ | 401 ✅ |
| `POST /api/v1/journals` | 201 ✅ | 403 ✅ | 403 ✅ | 403 ✅ | 401 ✅ |
| `POST /api/v1/journals/{id}/approve` | 403 ✅ | 204 ✅ | 403 ✅ | 403 ✅ | 401 ✅ |
| `POST /api/v1/journals/{id}/post` | 200 ✅ | 200 ✅ | 403 ✅ | 403 ✅ | 401 ✅ |
| `GET /api/v1/reports/trial-balance` | 200 ✅ | 200 ✅ | 200 ✅ | 200 ✅ | 401 ✅ |
| `POST /api/v1/periods/{p}/lock` | 403 ✅ | 403 ✅ | 403 ✅ | 200 ✅ | 401 ✅ |
| `GET /api/v1/audit-logs` | 403 ✅ | 403 ✅ | 200 ✅ | 200 ✅ | 401 ✅ |

Data uji dibuat per run: jurnal DRAFT (approve), jurnal APPROVED (post), kode akun `852328x` (x = kolom).
Lock periode memakai `2026-01` (idempoten). Sel 403/401 ditolak SEBELUM data disentuh.

## 4. Validasi token di resource server: signature, alg, iss, aud, exp

- ✅ Kontrol: token sah (dibuat dengan kunci lab) -> 200 (dapat: 200)
- ✅ Signature diubah satu karakter -> 401 (dapat: 401)
- ✅ alg none (tanpa signature) -> 401 (dapat: 401)
- ✅ iss = https://evil.example.com -> 401 (dapat: 401)
- ✅ aud = payroll-api -> 401 (dapat: 401)
- ✅ Kedaluwarsa 15 menit lalu -> 401 (dapat: 401)
```
Kontrol: token sah (dibuat dengan kunci lab) -> 200 
Signature diubah satu karakter         -> 401 WWW-Authenticate: Bearer error="invalid_token", error_description="An error occurred while attempting to decod
alg none (tanpa signature)             -> 401 WWW-Authenticate: Bearer error="invalid_token", error_description="Unsupported algorithm of none", error_uri="
iss = https://evil.example.com         -> 401 WWW-Authenticate: Bearer error="invalid_token", error_description="An error occurred while attempting to decod
aud = payroll-api                      -> 401 WWW-Authenticate: Bearer error="invalid_token", error_description="An error occurred while attempting to decod
Kedaluwarsa 15 menit lalu              -> 401 WWW-Authenticate: Bearer error="invalid_token", error_description="An error occurred while attempting to decod
```

## 5. Broken Object Level Authorization (OWASP API1)

```bash
# andi (AUTOCHEM-02) melihat jurnalnya sendiri
GET /journals/6  (andi)  -> 200 {"id":6,"entryNo":"JV-2026-0006","description":"Sewa kantor cabang AUTOCHEM-02 November 2026","createdBy":"andi"}
# budi (AUTOCHEM-01) menebak id yang sama
GET /journals/6  (budi)  -> 404 {"status":404,"title":"Not Found","detail":"Jurnal 6 tidak ditemukan"}
POST /journals/6/approve (rina) -> 404
jurnal 6 ada di daftar jurnal budi? false
```
- ✅ Pemilik (andi, AUTOCHEM-02) -> 200
- ✅ User perusahaan lain menebak id -> 404 (bukan 403, id tidak terkonfirmasi)
- ✅ Approver perusahaan lain -> 404
- ✅ Jurnal perusahaan lain tidak muncul di daftar
- ✅ Neraca saldo AUTOCHEM-02 tidak berisi saldo AUTOCHEM-01 (baris: 0)

## 6. Segregation of duties: pembuat ≠ penyetuju

```bash
# dedi memegang ACCOUNTANT + APPROVER, membuat jurnal 22
POST /journals/22/approve (dedi) -> 403 {"status":403,"title":"Segregation of Duties","detail":"Pembuat jurnal tidak boleh menyetujui jurnalnya sendiri"}
POST /journals/22/approve (rina) -> 204
```
- ✅ Pembuat menyetujui jurnalnya sendiri -> 403 walau punya role APPROVER
- ✅ Approver lain -> 204

## 7. Audit trail & token relay report-service

```json
GET /audit-logs?limit=5 (sari, AUDITOR) -> 200
{"action":"JOURNAL_APPROVED","reference":"JV-2026-0022","actor":"rina","occurredAt":"2026-12-09T22:23:32.504302Z"}
{"action":"JOURNAL_CREATED","reference":"JV-2026-0022","actor":"dedi","occurredAt":"2026-12-09T22:23:32.426400Z"}
{"action":"JOURNAL_POSTED","reference":"JV-2026-0020","actor":"rina","occurredAt":"2026-12-09T22:23:31.122595Z"}
{"action":"JOURNAL_POSTED","reference":"JV-2026-0019","actor":"budi","occurredAt":"2026-12-09T22:23:31.079377Z"}
{"action":"JOURNAL_APPROVED","reference":"JV-2026-0018","actor":"rina","occurredAt":"2026-12-09T22:23:30.976062Z"}
GET /audit-logs (budi, ACCOUNTANT) -> 403
```
- ✅ AUDITOR membaca audit trail -> 200
- ✅ Persetujuan rina atas jurnal dedi tercatat (JOURNAL_APPROVED)
- ✅ ACCOUNTANT membaca audit trail -> 403
```json
GET /reports/trial-balance?asOf=2026-11-30 (sari, AUTOCHEM-01) -> 200 {"source":"LIVE","asOf":"2026-11-30","totalDebit":700000000,"totalCredit":700000000,"balanced":true}
GET /reports/trial-balance?asOf=2026-11-30 (andi, AUTOCHEM-02) -> 200 {"source":"LIVE","lines":0,"totalDebit":0}
```
- ✅ report-service meneruskan token sari ke journal-service (LIVE, balanced)
- ✅ Laporan AUTOCHEM-02 terpisah dari AUTOCHEM-01

## Ringkasan

**73 lulus, 0 gagal.** Catatan:

- 401 = autentikasi gagal (tanpa token, signature/alg/iss/aud salah, kedaluwarsa) dengan header `WWW-Authenticate: Bearer ...`.
- 403 = token sah tetapi role tidak diizinkan, atau aturan berbasis data menolak (segregation of duties).
- 404 untuk data perusahaan lain: penyerang tidak bisa memastikan id mana yang ada (anti-BOLA).
- Semua error memakai error contract RFC 9457 + `correlationId`.
