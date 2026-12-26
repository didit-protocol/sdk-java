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
echo "Total: $total bytes (must be below 13 MB)"
(( total < 13000000 ))
