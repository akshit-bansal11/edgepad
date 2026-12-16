#!/usr/bin/env bash
# Installs vercel and linkinator from this folder's lockfile into the runner's temp folder (never into the tree a
# deploy uploads) and puts them on PATH for the job's later steps. Used by site-release.yml, and by site.yml so a
# lockfile that no longer installs fails a pull request instead of a release.
set -euo pipefail
here=$(dirname "$0")
tools="$RUNNER_TEMP/deploy-tools"
mkdir -p "$tools"
cp "$here/package.json" "$here/package-lock.json" "$tools"
npm ci --prefix "$tools" --ignore-scripts --no-audit --no-fund
echo "$tools/node_modules/.bin" >> "$GITHUB_PATH"
