#!/bin/sh
# One global version code for every APK (development and official): 100000 + number of commits on main's history.
# Commits are only ever added to main, so the code only goes up. It is above every code used before (the old
# scheme stayed below 1300), so installed builds can always be updated.
set -e
if [ "$(git rev-parse --is-shallow-repository)" = "true" ]; then
  echo "version.sh needs the full git history (checkout with fetch-depth: 0)" >&2
  exit 1
fi
N=$(git rev-list --count HEAD)
echo $((100000 + N))
