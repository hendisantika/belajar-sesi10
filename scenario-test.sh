#!/usr/bin/env bash
# Sesi 10 Step 10: uji end-to-end keamanan lewat gateway, hasilnya ditulis ke docs/sesi10-test-result.md
#   1. Token: POST /api/v1/auth/token (HTTP Basic) -> JWT RS256, isi payload (iss, sub, aud, exp, roles, company_id)
#   2. Alur slide "Uji End-to-End": 401 tanpa token, 200 auditor baca, 403 auditor tulis, 201 accountant,
#      403 accountant approve, 204 approver lain, 200 posting
#   3. Matriks akses role x endpoint (bukti 401/403)
#   4. Validasi token: diubah satu karakter, alg none, issuer lain, audience lain, kedaluwarsa -> 401
#   5. Broken Object Level Authorization (OWASP API1): id jurnal perusahaan lain -> 404
#   6. Segregation of duties: pembuat jurnal tidak boleh menyetujui jurnalnya sendiri -> 403
#   7. Audit trail (AUDITOR read-only) & token relay report-service -> journal-service
# Prasyarat: ./start-all.sh sudah berjalan (kunci RSA dibuat otomatis oleh ./generate-keys.sh).
set -uo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
GW="${GATEWAY_URL:-http://localhost:8080}"
API="$GW/api/v1"
OUT="$ROOT/docs/sesi10-test-result.md"
PRIVATE_KEY="$ROOT/auth-service/src/main/resources/keys/private.pem"
TODAY="$(TZ=Asia/Jakarta date +%F)"
RUN_ID="$(date +%H%M%S)"
PASS=0; FAIL=0
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT

command -v jq >/dev/null || { echo "butuh jq"; exit 1; }
command -v openssl >/dev/null || { echo "butuh openssl"; exit 1; }
curl -sf "$GW/actuator/health" >/dev/null || { echo "gateway belum jalan, jalankan ./start-all.sh"; exit 1; }

md()    { printf '%s\n' "$*" >>"$OUT"; }
code()  { md '```'"${2:-}"; printf '%s\n' "$1" >>"$OUT"; md '```'; }
check() { # check "deskripsi" kondisi(0/1)
  if [ "$2" = 0 ]; then PASS=$((PASS + 1)); md "- ✅ $1"; printf ' \033[1;32m✔\033[0m %s\n' "$1"
  else FAIL=$((FAIL + 1)); md "- ❌ $1"; printf ' \033[1;31m✘\033[0m %s\n' "$1"; fi
}
is() { [ "$1" = "$2" ] && echo 0 || echo 1; }

# http METHOD URL TOKEN [JSON] -> status code; body di $TMP/body, header di $TMP/headers
http() {
  local method="$1" url="$2" token="${3:-}" data="${4:-}" args=()
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$data" ] && args+=(-H 'Content-Type: application/json' -d "$data")
  curl -s -o "$TMP/body" -D "$TMP/headers" -w '%{http_code}' -X "$method" "${args[@]}" "$url"
}
token() { curl -s -u "$1:secret" -X POST "$API/auth/token" | jq -r .accessToken; }
b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
payload() { echo "$1" | cut -d. -f2 | tr '_-' '/+' | awk '{l=length($0)%4; if(l==2)$0=$0"=="; else if(l==3)$0=$0"="; print}' | openssl base64 -d -A 2>/dev/null; }
# Token buatan sendiri (hanya untuk uji negatif): ditandatangani private key lab, claim bisa diatur
forge() { # forge '<payload json>'
  local h p s
  h="$(printf '{"kid":"autochem-key-1","alg":"RS256"}' | b64url)"
  p="$(printf '%s' "$1" | b64url)"
  s="$(printf '%s.%s' "$h" "$p" | openssl dgst -sha256 -sign "$PRIVATE_KEY" -binary | b64url)"
  echo "$h.$p.$s"
}
journal_json() {
  printf '{"entryDate":"%s","description":"%s","lines":[{"accountCode":"6201","debit":%s},{"accountCode":"1101","credit":%s}]}' \
    "$TODAY" "$1" "$2" "$2"
}
create_journal() { # create_journal TOKEN DESKRIPSI NILAI -> id
  http POST "$API/journals" "$1" "$(journal_json "$2" "$3")" >/dev/null; jq -r .id "$TMP/body"
}

# ---------------------------------------------------------------- 0. Kesiapan
for svc in auth-service journal-service report-service; do
  i=0
  until [ "$(curl -s -o /dev/null -w '%{http_code}' "$GW/$svc/openapi.yml")" = 200 ]; do
    [ "$i" -ge 120 ] && { echo "gateway belum menemukan $svc di Eureka"; exit 1; }
    sleep 3; i=$((i + 3))
  done
done
if curl -s "$GW/actuator/circuitbreakers" | jq -e '[.circuitBreakers[].state] | index("OPEN")' >/dev/null; then
  echo "Circuit breaker gateway masih OPEN, menunggu 21 detik..."; sleep 21
fi

mkdir -p "$ROOT/docs"
cat >"$OUT" <<EOF
# Hasil Uji Sesi 10 — Spring Security, JWT, RBAC & OWASP

Dijalankan: $(TZ=Asia/Jakarta date '+%d-%m-%Y %H:%M:%S %Z') lewat \`./scenario-test.sh\` terhadap stack lokal
(\`./start-all.sh\`: config-server, eureka, auth/journal/report-service, gateway, PostgreSQL).
Semua request lewat gateway \`$GW\`. User lab (password \`secret\`):

| User  | Role                  | company_id  |
|-------|-----------------------|-------------|
| budi  | ACCOUNTANT            | AUTOCHEM-01 |
| rina  | APPROVER              | AUTOCHEM-01 |
| sari  | AUDITOR               | AUTOCHEM-01 |
| admin | ADMIN                 | AUTOCHEM-01 |
| dedi  | ACCOUNTANT + APPROVER | AUTOCHEM-01 |
| andi  | ACCOUNTANT            | AUTOCHEM-02 |

EOF

# ---------------------------------------------------------------- 1. Token
echo "==> 1. Mendapatkan & membaca token"
md "## 1. Mendapatkan & membaca token (Step 6)"
md ""
RESP="$(curl -s -u budi:secret -X POST "$API/auth/token")"
code "\$ curl -s -u budi:secret -X POST $API/auth/token | jq
$(echo "$RESP" | jq '.accessToken |= (.[0:60] + "...")')" "json"
TOKEN_BUDI="$(echo "$RESP" | jq -r .accessToken)"
TOKEN_RINA="$(token rina)"; TOKEN_SARI="$(token sari)"; TOKEN_ADMIN="$(token admin)"
TOKEN_DEDI="$(token dedi)"; TOKEN_ANDI="$(token andi)"
PAYLOAD="$(payload "$TOKEN_BUDI")"
md ""
md "Payload (bagian ke-2) hanya di-encode Base64URL, BUKAN dienkripsi — siapa pun bisa membacanya:"
code "\$ echo \"\$TOKEN\" | cut -d. -f2 | base64 -d | jq
$(echo "$PAYLOAD" | jq .)" "json"
HEADER="$(echo "$TOKEN_BUDI" | cut -d. -f1 | tr '_-' '/+' | awk '{l=length($0)%4; if(l==2)$0=$0"=="; else if(l==3)$0=$0"="; print}' | openssl base64 -d -A 2>/dev/null)"
check "Token RS256 dengan kid: \`$HEADER\`" "$(echo "$HEADER" | jq -e '.alg=="RS256" and .kid=="autochem-key-1"' >/dev/null && echo 0 || echo 1)"
check "\`expiresIn\` 900 detik (15 menit), \`tokenType\` Bearer" "$(echo "$RESP" | jq -e '.expiresIn==900 and .tokenType=="Bearer"' >/dev/null && echo 0 || echo 1)"
check "Claim iss, sub, aud, exp, iat, jti, roles, company_id lengkap" "$(echo "$PAYLOAD" | jq -e '.iss=="https://auth.autochem.id" and .sub=="budi" and .aud=="accounting-api" and .exp and .iat and .jti and .roles==["ACCOUNTANT"] and .company_id=="AUTOCHEM-01"' >/dev/null && echo 0 || echo 1)"
check "exp - iat = 900 detik" "$(is "$(echo "$PAYLOAD" | jq '.exp - .iat')" 900)"
S="$(curl -s -o /dev/null -w '%{http_code}' -u budi:salah -X POST "$API/auth/token")"
check "Password salah -> 401 (dapat: $S)" "$(is "$S" 401)"
S="$(http POST "$API/auth/token" "$TOKEN_BUDI")"
check "Bearer token tidak bisa dipakai menerbitkan token baru di /auth/token -> 401 (dapat: $S)" "$(is "$S" 401)"
S="$(http GET "$API/auth/me" "$TOKEN_RINA")"
check "GET /auth/me dengan Bearer -> $S $(jq -c . "$TMP/body")" "$(is "$S" 200)"

# ---------------------------------------------------------------- 2. Alur slide Step 10
echo "==> 2. Uji end-to-end (slide Step 10)"
md ""
md "## 2. Uji end-to-end lewat gateway (Step 10)"
md ""
S1="$(http GET "$API/journals/1")"; H401="$(grep -i '^www-authenticate' "$TMP/headers" | tr -d '\r')"; B401="$(jq -c . "$TMP/body")"
S2="$(http GET "$API/journals/1" "$TOKEN_SARI")"
S3="$(http POST "$API/journals" "$TOKEN_SARI" "$(journal_json "Uji auditor $RUN_ID" 100000)")"; B403="$(jq -c . "$TMP/body")"
S4="$(http POST "$API/journals" "$TOKEN_BUDI" "$(journal_json "Sewa genset $RUN_ID" 1500000)")"; JID="$(jq -r .id "$TMP/body")"
S5="$(http POST "$API/journals/$JID/approve" "$TOKEN_BUDI")"
S6="$(http POST "$API/journals/$JID/approve" "$TOKEN_RINA")"
S7="$(http POST "$API/journals/$JID/post" "$TOKEN_BUDI")"; POSTED="$(jq -c '{entryNo, status, createdBy, approvedBy}' "$TMP/body")"
code "GW=$API
curl -i \$GW/journals/1                                              # $S1
  $H401
  $B401
curl -i -H \"Authorization: Bearer \$TOKEN_SARI\" \$GW/journals/1      # $S2 auditor boleh baca
curl -i -X POST -H \"Authorization: Bearer \$TOKEN_SARI\" ... \$GW/journals   # $S3
  $B403
curl -s -X POST -H \"Authorization: Bearer \$TOKEN_BUDI\" ... \$GW/journals   # $S4 (id $JID)
curl -i -X POST -H \"Authorization: Bearer \$TOKEN_BUDI\" \$GW/journals/$JID/approve   # $S5
curl -i -X POST -H \"Authorization: Bearer \$TOKEN_RINA\" \$GW/journals/$JID/approve   # $S6
curl -s -X POST -H \"Authorization: Bearer \$TOKEN_BUDI\" \$GW/journals/$JID/post      # $S7
  $POSTED" "bash"
check "Tanpa token -> 401 + \`WWW-Authenticate: Bearer\` + ProblemDetail" "$(is "$S1" 401)"
check "WWW-Authenticate tidak membocorkan host/port internal service (OWASP A05)" \
  "$(echo "$H401" | grep -qE ':808[1-3]/' && echo 1 || echo 0)"
check "AUDITOR (sari) baca jurnal -> 200" "$(is "$S2" 200)"
check "AUDITOR (sari) buat jurnal -> 403" "$(is "$S3" 403)"
check "ACCOUNTANT (budi) buat jurnal -> 201" "$(is "$S4" 201)"
check "ACCOUNTANT (budi) approve -> 403 (role salah)" "$(is "$S5" 403)"
check "APPROVER lain (rina) approve -> 204" "$(is "$S6" 204)"
check "Jurnal APPROVED diposting -> 200, createdBy budi & approvedBy rina" "$(is "$S7" 200)"

# ---------------------------------------------------------------- 3. Matriks akses
echo "==> 3. Matriks akses"
md ""
md "## 3. Matriks akses role (bukti 401/403)"
md ""
md "Nilai = status HTTP yang **didapat**; ✅ = sesuai yang diharapkan (dalam kurung bila berbeda)."
md ""
# Data uji: jurnal DRAFT untuk approve, jurnal APPROVED untuk post
J_APPROVE="$(create_journal "$TOKEN_BUDI" "Matriks approve $RUN_ID" 110000)"
J_POST_ACC="$(create_journal "$TOKEN_BUDI" "Matriks post accountant $RUN_ID" 120000)"
J_POST_APP="$(create_journal "$TOKEN_BUDI" "Matriks post approver $RUN_ID" 130000)"
http POST "$API/journals/$J_POST_ACC/approve" "$TOKEN_RINA" >/dev/null
http POST "$API/journals/$J_POST_APP/approve" "$TOKEN_RINA" >/dev/null
ROLES="ACCOUNTANT:$TOKEN_BUDI APPROVER:$TOKEN_RINA AUDITOR:$TOKEN_SARI ADMIN:$TOKEN_ADMIN NONE:"
md "| Endpoint | ACCOUNTANT | APPROVER | AUDITOR | ADMIN | Tanpa token |"
md "|---|---|---|---|---|---|"
matrix_row() { # matrix_row "LABEL" METHOD PATH "exp_acc exp_app exp_aud exp_adm exp_none" [body-template]
  local label="$1" method="$2" path="$3" body_tpl="${5:-}" i=0 r role tok st body p row
  local expected=($4)
  row="| \`$label\` |"
  for r in $ROLES; do
    role="${r%%:*}"; tok="${r#*:}"; p="$path"; body=""
    [ -n "$body_tpl" ] && { body="${body_tpl//@ROLE@/$role}"; body="${body//@RD@/$((i + 1))}"; }
    case "$p" in *@POST@*) [ "$role" = APPROVER ] && p="${p//@POST@/$J_POST_APP}" || p="${p//@POST@/$J_POST_ACC}";; esac
    st="$(http "$method" "$API$p" "$tok" "$body")"
    if [ "$st" = "${expected[$i]}" ]; then row="$row $st ✅ |"; PASS=$((PASS + 1))
    else row="$row $st ❌ (${expected[$i]}) |"; FAIL=$((FAIL + 1)); printf ' \033[1;31m✘\033[0m %s %s sebagai %s: %s (harap %s)\n' "$method" "$p" "$role" "$st" "${expected[$i]}"; fi
    i=$((i + 1))
  done
  md "$row"
}
ACC_CODE="$(printf '8%05d' "$((10#$RUN_ID % 100000))")"
matrix_row "GET /api/v1/accounts" GET "/accounts" "200 200 200 200 401"
matrix_row "POST /api/v1/accounts" POST "/accounts" "201 403 403 201 401" \
  "{\"code\":\"${ACC_CODE}@RD@\",\"name\":\"Akun uji @ROLE@\",\"type\":\"ASSET\"}"
matrix_row "POST /api/v1/journals" POST "/journals" "201 403 403 403 401" "$(journal_json "Matriks create $RUN_ID" 90000)"
matrix_row "POST /api/v1/journals/{id}/approve" POST "/journals/$J_APPROVE/approve" "403 204 403 403 401"
matrix_row "POST /api/v1/journals/{id}/post" POST "/journals/@POST@/post" "200 200 403 403 401"
matrix_row "GET /api/v1/reports/trial-balance" GET "/reports/trial-balance?asOf=2026-11-30" "200 200 200 200 401"
matrix_row "POST /api/v1/periods/{p}/lock" POST "/periods/2026-01/lock" "403 403 403 200 401"
matrix_row "GET /api/v1/audit-logs" GET "/audit-logs" "403 403 200 200 401"
md ""
md "Data uji dibuat per run: jurnal DRAFT (approve), jurnal APPROVED (post), kode akun \`${ACC_CODE}x\` (x = kolom)."
md "Lock periode memakai \`2026-01\` (idempoten). Sel 403/401 ditolak SEBELUM data disentuh."
printf ' \033[1;32m✔\033[0m matriks akses selesai\n'

# ---------------------------------------------------------------- 4. Validasi token
echo "==> 4. Validasi token"
md ""
md "## 4. Validasi token di resource server: signature, alg, iss, aud, exp"
md ""
NOW="$(date +%s)"
claims() { # claims ISS AUD IAT EXP
  printf '{"iss":"%s","sub":"budi","aud":"%s","iat":%s,"nbf":%s,"exp":%s,"jti":"uji-%s","roles":["ACCOUNTANT"],"company_id":"AUTOCHEM-01"}' \
    "$1" "$2" "$3" "$3" "$4" "$RUN_ID"
}
VALID="$(forge "$(claims https://auth.autochem.id accounting-api "$NOW" "$((NOW + 900))")")"
# Ubah karakter PERTAMA signature. Jangan karakter terakhir: pada signature 256 byte, karakter base64url
# terakhir hanya membawa 2 bit bermakna, sehingga perubahan bisa saja tidak mengubah signature sama sekali.
SIG="$(echo "$TOKEN_BUDI" | cut -d. -f3)"; [ "${SIG:0:1}" = A ] && NEWC=B || NEWC=A
TAMPERED="$(echo "$TOKEN_BUDI" | cut -d. -f1-2).$NEWC${SIG:1}"
ALG_NONE="$(printf '{"alg":"none"}' | b64url).$(echo "$TOKEN_BUDI" | cut -d. -f2)."
WRONG_ISS="$(forge "$(claims https://evil.example.com accounting-api "$NOW" "$((NOW + 900))")")"
WRONG_AUD="$(forge "$(claims https://auth.autochem.id payroll-api "$NOW" "$((NOW + 900))")")"
EXPIRED="$(forge "$(claims https://auth.autochem.id accounting-api "$((NOW - 1800))" "$((NOW - 900))")")"
ROWS=""
for t in "Kontrol: token sah (dibuat dengan kunci lab)|VALID|200" "Signature diubah satu karakter|TAMPERED|401" \
         "alg none (tanpa signature)|ALG_NONE|401" "iss = https://evil.example.com|WRONG_ISS|401" \
         "aud = payroll-api|WRONG_AUD|401" "Kedaluwarsa 15 menit lalu|EXPIRED|401"; do
  IFS='|' read -r label var exp <<<"$t"
  st="$(http GET "$API/journals?size=1" "${!var}")"
  wa="$(grep -i '^www-authenticate' "$TMP/headers" | tr -d '\r' | cut -c1-110)"
  ROWS="$ROWS
$(printf '%-38s -> %s %s' "$label" "$st" "$wa")"
  check "$label -> $exp (dapat: $st)" "$(is "$st" "$exp")"
done
code "${ROWS#?}"

# ---------------------------------------------------------------- 5. BOLA
echo "==> 5. Broken Object Level Authorization"
md ""
md "## 5. Broken Object Level Authorization (OWASP API1)"
md ""
http GET "$API/journals?size=1" "$TOKEN_ANDI" >/dev/null
FOREIGN="$(jq -r '.content[0].id' "$TMP/body")"
SA="$(http GET "$API/journals/$FOREIGN" "$TOKEN_ANDI")"; OWN="$(jq -c '{id, entryNo, description, createdBy}' "$TMP/body")"
SB="$(http GET "$API/journals/$FOREIGN" "$TOKEN_BUDI")"; BOLA_BODY="$(jq -c '{status, title, detail}' "$TMP/body")"
SC="$(http POST "$API/journals/$FOREIGN/approve" "$TOKEN_RINA")"
http GET "$API/journals?size=100" "$TOKEN_BUDI" >/dev/null
IN_LIST="$(jq --argjson id "$FOREIGN" '[.content[].id] | index($id) != null' "$TMP/body")"
code "# andi (AUTOCHEM-02) melihat jurnalnya sendiri
GET /journals/$FOREIGN  (andi)  -> $SA $OWN
# budi (AUTOCHEM-01) menebak id yang sama
GET /journals/$FOREIGN  (budi)  -> $SB $BOLA_BODY
POST /journals/$FOREIGN/approve (rina) -> $SC
jurnal $FOREIGN ada di daftar jurnal budi? $IN_LIST" "bash"
check "Pemilik (andi, AUTOCHEM-02) -> 200" "$(is "$SA" 200)"
check "User perusahaan lain menebak id -> 404 (bukan 403, id tidak terkonfirmasi)" "$(is "$SB" 404)"
check "Approver perusahaan lain -> 404" "$(is "$SC" 404)"
check "Jurnal perusahaan lain tidak muncul di daftar" "$(is "$IN_LIST" false)"
http GET "$API/ledger/trial-balance?asOf=2026-11-30" "$TOKEN_ANDI" >/dev/null
check "Neraca saldo AUTOCHEM-02 tidak berisi saldo AUTOCHEM-01 (baris: $(jq '.lines | length' "$TMP/body"))" "$(is "$(jq '.lines | length' "$TMP/body")" 0)"

# ---------------------------------------------------------------- 6. Segregation of duties
echo "==> 6. Segregation of duties"
md ""
md "## 6. Segregation of duties: pembuat ≠ penyetuju"
md ""
JD="$(create_journal "$TOKEN_DEDI" "Jurnal dedi $RUN_ID" 175000)"
S1="$(http POST "$API/journals/$JD/approve" "$TOKEN_DEDI")"; SOD="$(jq -c '{status, title, detail}' "$TMP/body")"
S2="$(http POST "$API/journals/$JD/approve" "$TOKEN_RINA")"
code "# dedi memegang ACCOUNTANT + APPROVER, membuat jurnal $JD
POST /journals/$JD/approve (dedi) -> $S1 $SOD
POST /journals/$JD/approve (rina) -> $S2" "bash"
check "Pembuat menyetujui jurnalnya sendiri -> 403 walau punya role APPROVER" "$(is "$S1" 403)"
check "Approver lain -> 204" "$(is "$S2" 204)"

# ---------------------------------------------------------------- 7. Audit trail & token relay
echo "==> 7. Audit trail & token relay"
md ""
md "## 7. Audit trail & token relay report-service"
md ""
S1="$(http GET "$API/audit-logs?limit=5" "$TOKEN_SARI")"; AUDIT="$(jq -c '.[]' "$TMP/body")"
S2="$(http GET "$API/audit-logs" "$TOKEN_BUDI")"
code "GET /audit-logs?limit=5 (sari, AUDITOR) -> $S1
$AUDIT
GET /audit-logs (budi, ACCOUNTANT) -> $S2" "json"
check "AUDITOR membaca audit trail -> 200" "$(is "$S1" 200)"
check "Persetujuan rina atas jurnal dedi tercatat (JOURNAL_APPROVED)" "$(echo "$AUDIT" | jq -s -e 'any(.action=="JOURNAL_APPROVED" and .actor=="rina")' >/dev/null && echo 0 || echo 1)"
check "ACCOUNTANT membaca audit trail -> 403" "$(is "$S2" 403)"
S3="$(http GET "$API/reports/trial-balance?asOf=2026-11-30" "$TOKEN_SARI")"; TB="$(jq -c '{source, asOf, totalDebit, totalCredit, balanced}' "$TMP/body")"
S4="$(http GET "$API/reports/trial-balance?asOf=2026-11-30" "$TOKEN_ANDI")"; TB2="$(jq -c '{source, lines: (.lines | length), totalDebit}' "$TMP/body")"
code "GET /reports/trial-balance?asOf=2026-11-30 (sari, AUTOCHEM-01) -> $S3 $TB
GET /reports/trial-balance?asOf=2026-11-30 (andi, AUTOCHEM-02) -> $S4 $TB2" "json"
check "report-service meneruskan token sari ke journal-service (LIVE, balanced)" "$(echo "$TB" | jq -e '.source=="LIVE" and .balanced' >/dev/null && echo 0 || echo 1)"
check "Laporan AUTOCHEM-02 terpisah dari AUTOCHEM-01" "$(echo "$TB2" | jq -e '.lines==0' >/dev/null && echo 0 || echo 1)"

# ---------------------------------------------------------------- Ringkasan
md ""
md "## Ringkasan"
md ""
md "**$PASS lulus, $FAIL gagal.** Catatan:"
md ""
md "- 401 = autentikasi gagal (tanpa token, signature/alg/iss/aud salah, kedaluwarsa) dengan header \`WWW-Authenticate: Bearer ...\`."
md "- 403 = token sah tetapi role tidak diizinkan, atau aturan berbasis data menolak (segregation of duties)."
md "- 404 untuk data perusahaan lain: penyerang tidak bisa memastikan id mana yang ada (anti-BOLA)."
md "- Semua error memakai error contract RFC 9457 + \`correlationId\`."

printf '\nSelesai: %s lulus, %s gagal. Hasil: %s\n' "$PASS" "$FAIL" "docs/sesi10-test-result.md"
[ "$FAIL" = 0 ]
