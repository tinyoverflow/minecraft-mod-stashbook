#!/usr/bin/env bash
# Baut die Bookbinder-Version aus gradle.properties und legt sie ins lokale Maven-Repository.
set -euo pipefail
version=$(sed -n 's/^bookbinder_version=//p' "$(dirname "$0")/../gradle.properties")
source=${BOOKBINDER_REPOSITORY:-https://github.com/tinyoverflow/minecraft-mod-bookbinder.git}
folder=$(mktemp -d)
trap 'rm -rf "$folder"' EXIT
git -c advice.detachedHead=false clone --quiet --depth 1 --branch "v$version" "$source" "$folder"
cd "$folder"
# Sonst hielte Bookbinder den Tag, für den GitHub Stashbook baut, für seinen eigenen.
env -u GITHUB_REF_TYPE -u GITHUB_REF_NAME ./gradlew publishToMavenLocal
