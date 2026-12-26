#!/usr/bin/env bash
# Keep updating release PRs while Central's quota resets or the last release is too recent.
set -euo pipefail
# Allow a full day for the January 1 quota reset in an unknown time zone.
reset=$(date -u -d 2027-01-02 +%s)
now=$(date -u +%s)
allowed=false
if (( now >= reset )); then
  published=$(gh api "repos/$GITHUB_REPOSITORY/releases/latest" --jq .published_at)
  [[ $published =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z$ ]]
  last=$(date -u -d "$published" +%s)
  # December tags were refused by Central. Start the first interval with January's release.
  if (( last < reset || now - last >= 7 * 86400 )); then
    allowed=true
  fi
fi
echo "allowed=$allowed" >> "$GITHUB_OUTPUT"
