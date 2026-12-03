#!/bin/bash
# The compiler errors and failed assertions in a build log (xcodebuild, swift test) as GitHub annotations, so a failed
# run says file, line and message on its page and through the check-runs API, without anyone opening the log.
#   scripts/ci-annotate-errors.sh "$RUNNER_TEMP/build.log"
# Lines look like /Users/runner/work/x/x/ios/Sources/A.swift:12:5: error: message (an XCTest failure has no column).
# GitHub shows at most 10 errors a step, so they are counted, sorted and capped there; the log keeps them all.
set -uo pipefail
log=${1:?log file}
[ -f "$log" ] || exit 0
root=${GITHUB_WORKSPACE:-$PWD}
pattern='^(/[^:]+):([0-9]+)(:[0-9]+)?: (fatal )?error: (.*)$'
found=$(grep -E "$pattern" "$log" | sort -u)
[ -n "$found" ] || { echo "no error lines in $log"; exit 0; }
echo "$(printf '%s\n' "$found" | wc -l | tr -d ' ') error lines in $log"
printf '%s\n' "$found" | head -10 | while IFS= read -r line; do
  [[ $line =~ $pattern ]] || continue
  file=${BASH_REMATCH[1]#"$root"/}
  message=${BASH_REMATCH[5]//%/%25}
  echo "::error file=${file},line=${BASH_REMATCH[2]}::${message}"
done
