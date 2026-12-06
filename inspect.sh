#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")" && pwd)
cd "$root"

errors=0
warnings=0
foliage_main="canvas-server/src/main/java/io/foliagemc"
foliage_test="canvas-server/src/test/java/io/foliagemc"
report_dir=$(mktemp -d)
trap 'rm -rf "$report_dir"' EXIT

fail() { echo "error: $*"; errors=$((errors + 1)); }
warn() { echo "warning: $*"; warnings=$((warnings + 1)); }

mapfile -t sources < <(find "$foliage_main" "$foliage_test" -name '*.java' 2>/dev/null | sort)

if [[ ${#sources[@]} -gt 0 ]]; then
  while IFS= read -r hit; do fail "comment in FoliageMC source: $hit"; done < <(grep -nE '^\s*(//|/\*|\*)' "${sources[@]}" || true)
  while IFS= read -r hit; do fail "synchronized in FoliageMC source (needs docs justification): $hit"; done < <(grep -nE '\bsynchronized\b' "${sources[@]}" || true)
  while IFS= read -r hit; do fail "TODO marker in FoliageMC source: $hit"; done < <(grep -nE '\b(TODO|FIXME|XXX)\b' "${sources[@]}" || true)
  while IFS= read -r hit; do warn "BukkitScheduler use in FoliageMC source: $hit"; done < <(grep -nE 'Bukkit\.getScheduler\(\)' "${sources[@]}" || true)
fi

if ! ./gradlew --quiet :canvas-server:compileJava > "$report_dir/compile.log" 2>&1; then
  fail "canvas-server compileJava failed"
  sed -n '1,40p' "$report_dir/compile.log"
fi

mapfile -t main_sources < <(find "$foliage_main" -name '*.java' 2>/dev/null | sort)
if [[ ${#main_sources[@]} -gt 0 && $errors -eq 0 ]]; then
  classpath=$(./gradlew --quiet :canvas-server:printFoliageInspectClasspath 2>/dev/null | sed -n 's/^FOLIAGE_CLASSPATH=//p')
  if [[ -z "$classpath" ]]; then
    fail "could not resolve canvas-server classpath"
  elif ! javac --release 25 -Xlint:all -Xlint:-processing -Xlint:-classfile -Xlint:-serial -Werror -proc:none \
      -cp "$classpath" -d "$report_dir/classes" "${main_sources[@]}" > "$report_dir/lint.log" 2>&1; then
    fail "javac -Xlint:all -Werror on FoliageMC sources"
    sed -n '1,60p' "$report_dir/lint.log"
  fi
fi

if [[ -d "$foliage_test" ]]; then
  if ! ./gradlew --quiet :canvas-server:test --tests 'io.foliagemc.*' > "$report_dir/test.log" 2>&1; then
    fail "FoliageMC tests failed"
    grep -E 'FAILED|Exception|expected' "$report_dir/test.log" | head -40
  fi
fi

if git ls-files --error-unmatch build.gradle.kts >/dev/null 2>&1 && git diff --cached -U0 build.gradle.kts | grep -q '^+.*mavenLocal()'; then
  fail "staged build.gradle.kts contains a local mavenLocal() workaround"
fi

echo "inspect: $errors error(s), $warnings warning(s)"
[[ $errors -eq 0 && $warnings -eq 0 ]]
