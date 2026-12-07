#!/usr/bin/env bash
set -euo pipefail

BINARY="${1:?usage: smoke-native.sh <path-to-asuka-binary>}"
PORT="${SMOKE_PORT:-18091}"
TMP_DIR="$(mktemp -d)"
STORE_DIR="${TMP_DIR}/excavation-store"
LOG_FILE="${TMP_DIR}/asuka.log"

cleanup() {
  local rc=$?
  if [[ -n "${APP_PID:-}" ]] && kill -0 "${APP_PID}" 2>/dev/null; then
    kill -TERM "${APP_PID}" 2>/dev/null || true
    wait "${APP_PID}" 2>/dev/null || true
  fi
  if [[ "${rc}" -ne 0 && -f "${LOG_FILE}" ]]; then
    cat "${LOG_FILE}" >&2
  fi
  rm -rf "${TMP_DIR}"
}
trap cleanup EXIT

PORT="${PORT}" ASUKA_STORE_PATH="${STORE_DIR}" "${BINARY}" >"${LOG_FILE}" 2>&1 &
APP_PID=$!

READY=0
for _ in $(seq 1 40); do
  if curl -sf "http://127.0.0.1:${PORT}/api/excavations" >/dev/null 2>&1; then
    READY=1
    break
  fi
  if ! kill -0 "${APP_PID}" 2>/dev/null; then
    exit 1
  fi
  sleep 0.25
done

if [[ "${READY}" -ne 1 ]]; then
  exit 1
fi

CREATED="$(curl -sf -X POST -H "Content-Type: application/json" \
  -d '{"name":"Native Smoke Site","siteCode":"NSS-1","license":"CC0-1.0"}' \
  "http://127.0.0.1:${PORT}/api/excavations")"

EXC_ID="$(printf '%s' "${CREATED}" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p')"
if [[ -z "${EXC_ID}" ]]; then
  exit 1
fi

curl -sf -X POST -H "Content-Type: application/json" \
  -d '{"code":"C-1","trench":"T1","contextType":"DEPOSIT","description":"Lower clay"}' \
  "http://127.0.0.1:${PORT}/api/excavations/${EXC_ID}/contexts" >/dev/null

curl -sf -X POST -H "Content-Type: application/json" \
  -d '{"code":"C-2","trench":"T1","contextType":"DEPOSIT","description":"Upper floor"}' \
  "http://127.0.0.1:${PORT}/api/excavations/${EXC_ID}/contexts" >/dev/null

WORKSPACE="$(curl -sf "http://127.0.0.1:${PORT}/api/excavations/${EXC_ID}")"
printf '%s' "${WORKSPACE}" | grep -q "Native Smoke Site"
printf '%s' "${WORKSPACE}" | grep -q "C-2"

test -d "${STORE_DIR}/wal"

kill -TERM "${APP_PID}"
wait "${APP_PID}" || true
APP_PID=""

test -f "${STORE_DIR}/manifest.json" || test -d "${STORE_DIR}/wal"
