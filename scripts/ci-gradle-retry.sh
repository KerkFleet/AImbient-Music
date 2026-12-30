#!/usr/bin/env bash
# Retry Gradle when Forge, plugin, or dependency resolution fails transiently.
# Test, compile, and quality-check failures exit immediately.
set -euo pipefail

MAX_ATTEMPTS="${GRADLE_RETRY_MAX_ATTEMPTS:-3}"
DELAY_SECONDS="${GRADLE_RETRY_DELAY_SECONDS:-20}"
GRADLEW="${GRADLEW:-./gradlew}"

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <gradle-args...>" >&2
  exit 2
fi

if ! [[ "${MAX_ATTEMPTS}" =~ ^[1-9][0-9]*$ ]]; then
  echo "GRADLE_RETRY_MAX_ATTEMPTS must be a positive integer: ${MAX_ATTEMPTS}" >&2
  exit 2
fi

if ! [[ "${DELAY_SECONDS}" =~ ^[0-9]+$ ]]; then
  echo "GRADLE_RETRY_DELAY_SECONDS must be a non-negative integer: ${DELAY_SECONDS}" >&2
  exit 2
fi

is_transient_resolution_failure() {
  local log="$1"
  grep -Eiq \
    'Could not resolve|Could not GET|Could not HEAD|Could not download|Could not determine the dependencies|Plugin .+ was not found|Failed to apply plugin|Connection timed out|Connect timed out|Read timed out|Connection reset|UnknownHostException|Temporary failure in name resolution|Network is unreachable|Received status code (429|502|503|504)|503 Service Unavailable|502 Bad Gateway|504 Gateway Timeout|Premature end of Content-Length|unexpected end of stream|Remote host terminated the handshake|peer not authenticated' \
    "${log}"
}

attempt=1
while true; do
  log="$(mktemp)"
  set +e
  "${GRADLEW}" "$@" 2>&1 | tee "${log}"
  status=${PIPESTATUS[0]}
  set -e

  if [[ ${status} -eq 0 ]]; then
    rm -f "${log}"
    exit 0
  fi

  if (( attempt >= MAX_ATTEMPTS )) || ! is_transient_resolution_failure "${log}"; then
    rm -f "${log}"
    exit "${status}"
  fi

  echo "Transient Gradle dependency or plugin resolution failure (attempt ${attempt}/${MAX_ATTEMPTS}); retrying in ${DELAY_SECONDS}s"
  rm -f "${log}"
  attempt=$((attempt + 1))
  if (( DELAY_SECONDS > 0 )); then
    sleep "${DELAY_SECONDS}"
  fi
done
