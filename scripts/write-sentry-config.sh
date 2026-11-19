#!/usr/bin/env bash
# Writes the Sentry DSN built into release builds, so they send error reports. The repository's copy is
# empty, which keeps development builds (and anyone's own build without a DSN) from sending anything.
#
#   SENTRY_DSN=https://key@sentry.example.org/2 scripts/write-sentry-config.sh
#
# With SENTRY_DSN empty or unset it leaves the file alone. Self-hosters can point this at their own
# Sentry project. Used by .github/actions/prepare-build; see docs/diagnostics.md.
set -euo pipefail

cd "$(dirname "$0")/.."
target="app/runtime/src/commonMain/composeResources/files/diagnostics/sentry.json"

if [[ -z "${SENTRY_DSN:-}" ]]; then
  echo "SENTRY_DSN is empty: leaving $target as it is (no error reports)"
  exit 0
fi

jq -n --arg dsn "$SENTRY_DSN" '{dsn: $dsn}' > "$target"
echo "Wrote $target"
