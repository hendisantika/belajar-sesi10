#!/usr/bin/env bash
# Sesi 10 Step 1: buat pasangan kunci RSA 2048-bit untuk JWT RS256.
#
#   ./generate-keys.sh            # buat bila belum ada
#   ./generate-keys.sh --force    # rotasi: buat kunci baru (token lama otomatis tidak valid lagi)
#
# Penempatan:
#   auth-service    : private.pem (RAHASIA) + public.pem  -> menandatangani
#   journal-service : public.pem saja                     -> memverifikasi
#   report-service  : public.pem saja                     -> memverifikasi
# private.pem TIDAK di-commit (lihat .gitignore). Produksi: secret manager / Kubernetes Secret.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
AUTH_KEYS="$ROOT/auth-service/src/main/resources/keys"

if [ -f "$AUTH_KEYS/private.pem" ] && [ "${1:-}" != "--force" ]; then
  echo "Kunci sudah ada: $AUTH_KEYS (pakai --force untuk membuat ulang)"
  exit 0
fi

mkdir -p "$AUTH_KEYS"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$AUTH_KEYS/private.pem" 2>/dev/null
openssl rsa -in "$AUTH_KEYS/private.pem" -pubout -out "$AUTH_KEYS/public.pem" 2>/dev/null
chmod 600 "$AUTH_KEYS/private.pem"

for svc in journal-service report-service; do
  mkdir -p "$ROOT/$svc/src/main/resources/keys"
  cp "$AUTH_KEYS/public.pem" "$ROOT/$svc/src/main/resources/keys/public.pem"
done
echo "Kunci RSA dibuat: auth-service (private+public), journal-service & report-service (public)."
echo "Build ulang agar kunci ikut ke jar: ./mvnw -DskipTests package"
