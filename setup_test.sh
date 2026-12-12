#!/usr/bin/env bash
# =====================================================================
# setup_test.sh - tests for the pure helper functions in setup.sh.
# Sources setup.sh (main does not run) and checks each helper with
# normal, edge and failure inputs. Installs nothing, touches no DB.
#
# Run:  bash setup_test.sh
# =====================================================================
set -uo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$HERE/setup.sh"
set +e                     # tests check exit codes themselves
SETUP_DEBUG=0

PASS=0
FAIL=0
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

check() {   # check <name> <expected> <actual>
  if [[ "$2" == "$3" ]]; then
    printf '[TEST] PASS  %-45s -> %s\n' "$1" "$3"; PASS=$((PASS + 1))
  else
    printf '[TEST] FAIL  %-45s expected=[%s] got=[%s]\n' "$1" "$2" "$3"; FAIL=$((FAIL + 1))
  fi
}

echo "== parse_java_major =="
check "openjdk 25"            25 "$(parse_java_major 'openjdk version "25.0.4.1" 2026-08-18')"
check "oracle 21"             21 "$(parse_java_major 'java version "21.0.2" 2024-01-16 LTS')"
check "legacy 1.8"            8  "$(parse_java_major 'java version "1.8.0_392"')"
check "plain major only"      26 "$(parse_java_major 'openjdk version "26" 2026-03-17')"
check "early access 27-ea"    27 "$(parse_java_major 'openjdk version "27-ea" 2026-09-01')"
parse_java_major 'command not found' >/dev/null 2>&1
check "garbage input fails"   1  "$?"
parse_java_major '' >/dev/null 2>&1
check "empty input fails"     1  "$?"

echo "== detect_os / detect_arch (uname mocked) =="
uname() { case "$1" in -s) echo "$FAKE_S" ;; -m) echo "$FAKE_M" ;; esac; }
FAKE_S=Linux;                 check "Linux -> linux"          linux   "$(detect_os)"
FAKE_S=MINGW64_NT-10.0-22631; check "Git Bash -> windows"     windows "$(detect_os)"
FAKE_S=MSYS_NT-10.0;          check "MSYS -> windows"         windows "$(detect_os)"
FAKE_S=Darwin; (detect_os) >/dev/null 2>&1
check "macOS rejected (exit 1)" 1 "$?"
FAKE_M=x86_64;  check "x86_64 -> x64"       x64     "$(detect_arch)"
FAKE_M=aarch64; check "aarch64 -> aarch64"  aarch64 "$(detect_arch)"
FAKE_M=arm64;   check "arm64 -> aarch64"    aarch64 "$(detect_arch)"
FAKE_M=i686; (detect_arch) >/dev/null 2>&1
check "i686 rejected (exit 1)" 1 "$?"
unset -f uname

echo "== gen_hex =="
h="$(gen_hex 16)"
check "16 bytes -> 32 chars"  32 "${#h}"
check "only hex chars"        yes "$([[ "$h" =~ ^[0-9a-f]+$ ]] && echo yes || echo no)"
check "two calls differ"      yes "$([[ "$(gen_hex 16)" != "$(gen_hex 16)" ]] && echo yes || echo no)"
h="$(gen_hex 48)"
check "JWT secret length (48 bytes)" 96 "${#h}"

echo "== env_quote (value survives sourcing) =="
for v in 'simple' "it's" 'sp ace' '$HOME `x` "q"' '' 'a\b'; do
  line="X=$(env_quote "$v")"
  got="$(bash -c "$line; printf '%s' \"\$X\"")"
  check "round trip [$v]" "$v" "$got"
done

echo "== sql_escape =="
check "quote doubled"     "it''s"   "$(sql_escape "it's")"
check "backslash doubled" 'a\\b'    "$(sql_escape 'a\b')"
check "plain unchanged"   "Ob1_abc" "$(sql_escape 'Ob1_abc')"

echo "== write_env_file + load_env =="
ENV_FILE="$WORK/.env"
SEED_ADMIN_EMAIL='hr@example.com'
SEED_ADMIN_PASSWORD="pa'ss \$word"
write_env_file "$ENV_FILE" 'Ob1_dbpw' 'jwtsecret0123456789012345678901234'
check "file created"   yes "$([[ -f "$ENV_FILE" ]] && echo yes || echo no)"
check "mode is 600"    600 "$(stat -c %a "$ENV_FILE" 2>/dev/null)"
unset DB_URL DB_USERNAME DB_PASSWORD JWT_SECRET SEED_ADMIN_PASSWORD
load_env
check "DB_URL"         "jdbc:mysql://127.0.0.1:3306/onboarding_db?serverTimezone=UTC" "$DB_URL"
check "DB_USERNAME"    onboarding_app "$DB_USERNAME"
check "DB_PASSWORD"    Ob1_dbpw "$DB_PASSWORD"
check "seed password with quote + \$" "pa'ss \$word" "$SEED_ADMIN_PASSWORD"
printf "DB_URL='x'\n" >"$ENV_FILE"
(unset DB_USERNAME DB_PASSWORD JWT_SECRET; load_env) >/dev/null 2>&1
check "incomplete .env rejected" 1 "$?"

echo "== parse_args =="
SKIP_INSTALL=0 SKIP_TESTS=0 RUN_ONLY=0; parse_args --skip-tests
check "--skip-tests"   "0 1 0" "$SKIP_INSTALL $SKIP_TESTS $RUN_ONLY"
SKIP_INSTALL=0 SKIP_TESTS=0 RUN_ONLY=0; parse_args --run-only
check "--run-only implies skips" "1 1 1" "$SKIP_INSTALL $SKIP_TESTS $RUN_ONLY"
(parse_args --bogus) >/dev/null 2>&1
check "unknown flag rejected" 1 "$?"

echo "== mvnw_run (wrappers stubbed) =="
SAVED_PROJECT_DIR="$PROJECT_DIR"
PROJECT_DIR="$WORK/proj"; mkdir -p "$PROJECT_DIR"
printf '#!/usr/bin/env bash\necho "mvnw $*"\nexit "${FAKE_RC:-0}"\n' >"$PROJECT_DIR/mvnw"
chmod +x "$PROJECT_DIR/mvnw"
cmd.exe() { echo "cmd $* JAVA_HOME=$JAVA_HOME"; return "${FAKE_RC:-0}"; }
cygpath() { echo 'C:\jdk'; }
JAVA_HOME=/c/jdk
OS=linux;   check "linux uses ./mvnw"          "mvnw -B test" "$(mvnw_run -B test)"
OS=windows; check "windows uses mvnw.cmd"      'cmd //c mvnw.cmd -B test JAVA_HOME=C:\jdk' "$(mvnw_run -B test)"
OS=windows; check "windows keeps all args"     'cmd //c mvnw.cmd -B -q -DskipTests package JAVA_HOME=C:\jdk' "$(mvnw_run -B -q -DskipTests package)"
OS=linux;   FAKE_RC=3 mvnw_run -B test >/dev/null 2>&1
check "linux failure code passed back"   3 "$?"
OS=windows; FAKE_RC=5 mvnw_run -B test >/dev/null 2>&1
check "windows failure code passed back" 5 "$?"
check "JAVA_HOME unchanged after call"   /c/jdk "$JAVA_HOME"
unset -f cmd.exe cygpath
PROJECT_DIR="$SAVED_PROJECT_DIR"; OS=""

echo
echo "[TEST] Result: $PASS passed, $FAIL failed"
(( FAIL == 0 ))
