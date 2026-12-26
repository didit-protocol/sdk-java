#!/usr/bin/env bash
set -euo pipefail
version=$(sed -n 's/^version=//p' gradle.properties)
total=0
for suffix in '' -sources -javadoc; do
  jar="build/libs/didit-java-$version$suffix.jar"
  bytes=$(stat -c %s "$jar")
  echo "$jar: $bytes bytes"
  (( bytes > 0 ))
  total=$((total + bytes))
done
echo "Total: $total bytes"
if (( total >= 15000000 )); then
  echo "::error::Combined release size must be below 15 MB."
  exit 1
elif (( total >= 13000000 )); then
  echo "::warning::Combined release size reached 13 MB. Review before it reaches 15 MB."
fi
