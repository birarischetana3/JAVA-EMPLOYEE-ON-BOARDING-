#!/usr/bin/env bash
# =====================================================================
# setup.sh - one-command install, setup and run for the
# Employee Onboarding System (JAVA-W1-001).
#
# Works on: Linux (Fedora/RHEL, Ubuntu/Debian, Arch), WSL, and
#           Windows through Git Bash.
#
# Steps:
#   1. JDK 25     - uses an installed JDK 25+, otherwise downloads a
#                   portable Eclipse Temurin 25 into .tools/jdk
#                   (SHA-256 checked, no admin rights needed).
#   2. MySQL      - installs MySQL if missing (dnf / apt / pacman /
#                   winget) and makes sure the server is running.
#   3. Database   - creates onboarding_db, loads database/schema.sql on
#                   an empty DB, and creates a dedicated app user
#                   "onboarding_app" with rights on onboarding_db only.
#   4. .env       - generates DB password + JWT secret, asks for the
#                   first HR admin login, writes .env (mode 600).
#   5. Test       - ./mvnw test (mvnw.cmd on Windows)
#   6. Build      - ./mvnw -DskipTests package (mvnw.cmd on Windows)
#   7. Run        - java -jar target/onboarding-0.0.1-SNAPSHOT.jar
#
# Usage:  ./setup.sh [--skip-install] [--skip-tests] [--run-only] [--help]
# Debug:  SETUP_DEBUG=0 ./setup.sh   hides the [DEBUG][...] lines.
# =====================================================================
set -Eeuo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TOOLS_DIR="$PROJECT_DIR/.tools"
ENV_FILE="$PROJECT_DIR/.env"
SCHEMA_FILE="$PROJECT_DIR/database/schema.sql"
JAR_FILE="$PROJECT_DIR/target/onboarding-0.0.1-SNAPSHOT.jar"
ADMIN_CNF="$TOOLS_DIR/mysql-admin.cnf"   # only used for the Windows user-mode MySQL
DB_NAME="onboarding_db"
DB_APP_USER="onboarding_app"
REQUIRED_JAVA=25
SETUP_DEBUG="${SETUP_DEBUG:-1}"

SKIP_INSTALL=0
SKIP_TESTS=0
RUN_ONLY=0
OS=""
ARCH=""
ADMIN_CMD=()       # mysql command line with admin rights, set by resolve_mysql_admin
TMP_FILES=()

# ---------------------------------------------------------------- logging
log()   { printf '[INFO] %s\n' "$*"; }
warn()  { printf '[WARN] %s\n' "$*" >&2; }
die()   { printf '[ERROR] %s\n' "$*" >&2; exit 1; }
debug() {
  # Prints to stderr so functions that "return" values on stdout stay clean.
  if [[ "$SETUP_DEBUG" == "1" ]]; then
    printf '[DEBUG][%s] %s\n' "${FUNCNAME[1]:-main}" "$*" >&2
  fi
  return 0
}

cleanup() {
  local f
  for f in "${TMP_FILES[@]:-}"; do [[ -n "$f" ]] && rm -f "$f"; done
  return 0
}
trap cleanup EXIT

usage() {
  sed -n '2,27p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

# ---------------------------------------------------------------- args
parse_args() {
  debug "enter args=[$*]"
  while [[ $# -gt 0 ]]; do
    case "$1" in
      --skip-install) SKIP_INSTALL=1 ;;
      --skip-tests)   SKIP_TESTS=1 ;;
      --run-only)     RUN_ONLY=1; SKIP_INSTALL=1; SKIP_TESTS=1 ;;
      -h|--help)      usage; exit 0 ;;
      *) die "Unknown option: $1 (see --help)" ;;
    esac
    shift
  done
  debug "exit SKIP_INSTALL=$SKIP_INSTALL SKIP_TESTS=$SKIP_TESTS RUN_ONLY=$RUN_ONLY"
}

# ---------------------------------------------------------------- platform
# Maps `uname -s` to linux | windows. Git Bash / MSYS / Cygwin count as windows.
detect_os() {
  local kernel
  kernel="$(uname -s)"
  debug "enter uname -s=$kernel"
  case "$kernel" in
    Linux*)                     echo "linux" ;;
    MINGW*|MSYS*|CYGWIN*)       echo "windows" ;;
    *) die "Unsupported OS '$kernel'. Use Linux, WSL, or Git Bash on Windows." ;;
  esac
}

# Maps `uname -m` to the Adoptium architecture name.
detect_arch() {
  local machine
  machine="$(uname -m)"
  debug "enter uname -m=$machine"
  case "$machine" in
    x86_64|amd64)   echo "x64" ;;
    aarch64|arm64)  echo "aarch64" ;;
    *) die "Unsupported CPU architecture '$machine'." ;;
  esac
}

# Converts a path to the form native Windows programs understand (C:/x/y).
# No-op on Linux.
native_path() {
  if [[ "$OS" == "windows" ]]; then cygpath -m "$1"; else echo "$1"; fi
}

# Random hex string, $1 bytes long (2 hex chars per byte). Uses /dev/urandom,
# no openssl needed, and avoids SIGPIPE issues under `set -o pipefail`.
gen_hex() {
  od -An -N"$1" -tx1 /dev/urandom | tr -d ' \n'
}

# Wraps a value in single quotes for a POSIX shell file (.env is sourced).
# Turns  it's  into  'it'\''s'
env_quote() {
  local v="$1"
  printf "'%s'" "${v//\'/\'\\\'\'}"
}

# Escapes a value for a single-quoted MySQL string:  \ -> \\  and  ' -> ''
sql_escape() {
  local v="${1//\\/\\\\}"
  printf '%s' "${v//\'/\'\'}"
}

# ---------------------------------------------------------------- step 1: JDK
# Turns the first line of `java -version` into the major number.
#   openjdk version "25.0.4.1" ...  -> 25
#   java version "1.8.0_392"        -> 8
parse_java_major() {
  local line="$1" ver major
  ver="$(sed -n 's/.*version "\([^"]*\)".*/\1/p' <<<"$line")"
  [[ -z "$ver" ]] && { debug "no version in '$line'"; return 1; }
  if [[ "$ver" == 1.* ]]; then major="$(cut -d. -f2 <<<"$ver")"
  else major="${ver%%[.+-]*}"; fi
  [[ "$major" =~ ^[0-9]+$ ]] || return 1
  debug "line='$line' -> version=$ver major=$major"
  echo "$major"
}

# Prints java.home of the given java binary.
java_home_of() {
  local home
  home="$("$1" -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java.home = //p' | tr -d '\r')"
  [[ "$OS" == "windows" && -n "$home" ]] && home="$(cygpath -u "$home")"
  echo "$home"
}

# Returns 0 and prints java.home if $1 is a usable JDK >= REQUIRED_JAVA.
check_java() {
  local bin="$1" major
  [[ -x "$bin" ]] || command -v "$bin" >/dev/null 2>&1 || return 1
  major="$(parse_java_major "$("$bin" -version 2>&1 | head -n1)")" || return 1
  debug "candidate=$bin major=$major"
  (( major >= REQUIRED_JAVA )) || return 1
  java_home_of "$bin"
}

download_jdk() {
  local os_name="$OS" api json block link checksum ext archive actual extract_dir top
  api="https://api.adoptium.net/v3/assets/latest/${REQUIRED_JAVA}/hotspot?architecture=${ARCH}&image_type=jdk&os=${os_name}&vendor=eclipse"
  debug "enter api=$api"
  log "Downloading portable Eclipse Temurin JDK ${REQUIRED_JAVA} into .tools/jdk ..."

  json="$(curl -fsSL --retry 3 "$api")" || die "Cannot reach the Adoptium API. Check your internet connection."
  # Only read the "package" object (Windows also has an "installer" object).
  block="$(sed -n '/"package"/,/}/p' <<<"$json")"
  link="$(sed -n 's/.*"link": *"\([^"]*\)".*/\1/p' <<<"$block" | head -n1)"
  checksum="$(sed -n 's/.*"checksum": *"\([0-9a-f]*\)".*/\1/p' <<<"$block" | head -n1)"
  [[ -n "$link" && -n "$checksum" ]] || die "Could not read the JDK download link from the Adoptium API."
  debug "link=$link sha256=$checksum"

  if [[ "$link" == *.zip ]]; then ext="zip"; else ext="tar.gz"; fi
  mkdir -p "$TOOLS_DIR"
  archive="$TOOLS_DIR/jdk-download.$ext"
  curl -fL --retry 3 -o "$archive" "$link" || die "JDK download failed."

  actual="$(sha256sum "$archive" | cut -d' ' -f1)"
  debug "downloaded sha256=$actual"
  if [[ "$actual" != "$checksum" ]]; then
    rm -f "$archive"
    die "JDK checksum mismatch (expected $checksum, got $actual). Download deleted."
  fi

  extract_dir="$TOOLS_DIR/jdk-extract"
  rm -rf "$extract_dir" "$TOOLS_DIR/jdk"
  mkdir -p "$extract_dir"
  if [[ "$ext" == "zip" ]]; then
    if command -v unzip >/dev/null 2>&1; then
      unzip -q "$archive" -d "$extract_dir"
    else
      powershell.exe -NoProfile -Command \
        "Expand-Archive -LiteralPath '$(cygpath -w "$archive")' -DestinationPath '$(cygpath -w "$extract_dir")' -Force"
    fi
  else
    tar -xzf "$archive" -C "$extract_dir"
  fi
  top="$(find "$extract_dir" -mindepth 1 -maxdepth 1 -type d | head -n1)"
  [[ -n "$top" ]] || die "JDK archive was empty."
  mv "$top" "$TOOLS_DIR/jdk"
  rm -rf "$extract_dir" "$archive"
  debug "exit installed=$TOOLS_DIR/jdk"
}

ensure_java() {
  debug "enter JAVA_HOME=${JAVA_HOME:-<unset>}"
  local home="" candidate
  local -a candidates=()
  [[ -n "${JAVA_HOME:-}" ]] && candidates+=("$JAVA_HOME/bin/java")
  candidates+=("$TOOLS_DIR/jdk/bin/java" "java")

  for candidate in "${candidates[@]}"; do
    if home="$(check_java "$candidate")" && [[ -n "$home" ]]; then break; fi
    home=""
  done

  if [[ -z "$home" ]]; then
    (( SKIP_INSTALL )) && die "JDK ${REQUIRED_JAVA}+ not found and --skip-install/--run-only was given."
    download_jdk
    home="$(check_java "$TOOLS_DIR/jdk/bin/java")" || die "Downloaded JDK does not run."
  fi

  export JAVA_HOME="$home"
  export PATH="$JAVA_HOME/bin:$PATH"
  log "Using JDK at $JAVA_HOME"
  debug "exit JAVA_HOME=$JAVA_HOME"
}

# ---------------------------------------------------------------- step 2: MySQL
mysql_alive() {
  mysqladmin --connect-timeout=2 --protocol=TCP -h 127.0.0.1 -P 3306 ping >/dev/null 2>&1
}

wait_for_mysql() {
  local i
  for i in $(seq 1 30); do
    if mysql_alive; then debug "MySQL up after ${i}s"; return 0; fi
    sleep 1
  done
  return 1
}

install_mysql_linux() {
  debug "enter"
  if command -v dnf >/dev/null 2>&1; then
    log "Installing MySQL server with dnf (needs sudo) ..."
    sudo dnf install -y mysql-server
  elif command -v apt-get >/dev/null 2>&1; then
    log "Installing MySQL server with apt (needs sudo) ..."
    sudo apt-get update
    if ! sudo DEBIAN_FRONTEND=noninteractive apt-get install -y mysql-server; then
      warn "mysql-server is not available (plain Debian). Installing MariaDB, which is MySQL-compatible but not officially tested with this app."
      sudo DEBIAN_FRONTEND=noninteractive apt-get install -y mariadb-server
    fi
  elif command -v pacman >/dev/null 2>&1; then
    warn "Arch has no MySQL in the official repos. Installing MariaDB (MySQL-compatible, not officially tested with this app)."
    sudo pacman -S --needed --noconfirm mariadb
    if [[ ! -d /var/lib/mysql/mysql ]]; then
      sudo mariadb-install-db --user=mysql --basedir=/usr --datadir=/var/lib/mysql
    fi
  else
    die "No supported package manager (dnf, apt, pacman). Install MySQL 8 yourself, then rerun with --skip-install."
  fi
}

start_mysql_linux() {
  debug "enter"
  local svc
  for svc in mysqld mysql mariadb; do
    if [[ -d /run/systemd/system ]]; then
      if sudo systemctl enable --now "$svc" >/dev/null 2>&1; then debug "started systemd unit $svc"; return 0; fi
    elif sudo service "$svc" start >/dev/null 2>&1; then
      debug "started service $svc (no systemd, e.g. WSL)"; return 0
    fi
  done
  return 1
}

# Puts the MySQL bin folder on PATH (Windows). Returns 1 if not installed.
find_mysql_windows() {
  local bin
  command -v mysqld >/dev/null 2>&1 && return 0
  bin="$(ls -d "/c/Program Files/MySQL/MySQL Server "*/bin 2>/dev/null | sort -V | tail -n1 || true)"
  debug "MySQL bin dir='${bin:-<none>}'"
  [[ -n "$bin" ]] || return 1
  export PATH="$bin:$PATH"
}

start_mysql_windows() {
  debug "enter"
  local svc datadir
  # 1. An installed Windows service (for example from MySQL Configurator).
  svc="$(sc.exe query state= all 2>/dev/null | tr -d '\r' | sed -n 's/^SERVICE_NAME: \(MySQL[^ ]*\)$/\1/Ip' | head -n1 || true)"
  if [[ -n "$svc" ]]; then
    log "Starting Windows service $svc ..."
    sc.exe start "$svc" >/dev/null 2>&1 || warn "Could not start service $svc (try Git Bash as Administrator)."
    return 0
  fi

  # 2. No service: run MySQL as a normal user process with data in .tools/.
  datadir="$TOOLS_DIR/mysql-data"
  if [[ ! -d "$datadir/mysql" ]]; then
    log "Initialising a local MySQL data folder in .tools/mysql-data ..."
    mkdir -p "$TOOLS_DIR"
    mysqld --initialize-insecure --datadir="$(native_path "$datadir")" --console >"$TOOLS_DIR/mysql-init.log" 2>&1 \
      || die "mysqld --initialize failed. See .tools/mysql-init.log"
    touch "$TOOLS_DIR/.mysql-fresh"
  fi
  log "Starting local MySQL (log: .tools/mysql.log) ..."
  nohup mysqld --datadir="$(native_path "$datadir")" --port=3306 --bind-address=127.0.0.1 --console \
    >"$TOOLS_DIR/mysql.log" 2>&1 &
  disown || true
  debug "mysqld pid=$!"
}

# After a fresh user-mode init, root has no password. Give it a random one
# and keep it in .tools/mysql-admin.cnf (gitignored) for later runs.
secure_fresh_windows_root() {
  [[ -f "$TOOLS_DIR/.mysql-fresh" ]] || return 0
  debug "enter"
  local pw
  pw="Rt1_$(gen_hex 16)"
  mysql --protocol=TCP -h 127.0.0.1 -P 3306 -u root \
    -e "ALTER USER 'root'@'localhost' IDENTIFIED BY '$pw';" \
    || die "Could not set the MySQL root password."
  (umask 077; printf '[client]\nuser=root\npassword=%s\nhost=127.0.0.1\nport=3306\nprotocol=TCP\n' "$pw" >"$ADMIN_CNF")
  rm -f "$TOOLS_DIR/.mysql-fresh"
  log "Local MySQL root password saved to .tools/mysql-admin.cnf"
}

ensure_mysql() {
  debug "enter OS=$OS"
  if [[ "$OS" == "windows" ]]; then
    if ! find_mysql_windows; then
      (( SKIP_INSTALL )) && die "MySQL not found and --skip-install/--run-only was given."
      command -v winget.exe >/dev/null 2>&1 || die "winget not found. Install 'App Installer' from the Microsoft Store, or install MySQL 8 yourself."
      log "Installing MySQL with winget (a Windows admin prompt may appear) ..."
      winget.exe install -e --id Oracle.MySQL --silent --accept-package-agreements --accept-source-agreements \
        || die "winget install Oracle.MySQL failed."
      find_mysql_windows || die "MySQL installed but its bin folder was not found under C:\\Program Files\\MySQL."
    fi
    mysql_alive || start_mysql_windows
    wait_for_mysql || die "MySQL did not start in 30s. See .tools/mysql.log"
    secure_fresh_windows_root
  else
    if ! command -v mysql >/dev/null 2>&1 || ! command -v mysqladmin >/dev/null 2>&1 || ! mysql_alive; then
      if ! command -v mysql >/dev/null 2>&1; then
        (( SKIP_INSTALL )) && die "MySQL not found and --skip-install/--run-only was given."
        install_mysql_linux
      fi
      mysql_alive || start_mysql_linux || die "Could not start the MySQL service."
    fi
    wait_for_mysql || die "MySQL did not answer on 127.0.0.1:3306 within 30s."
  fi
  log "MySQL is running on 127.0.0.1:3306"
}

# ---------------------------------------------------------------- step 3: database
# Finds a working admin login, tried in this order:
#   .tools/mysql-admin.cnf -> sudo mysql (socket auth, Ubuntu/MariaDB)
#   -> root with no password (fresh Fedora) -> ask for the root password.
resolve_mysql_admin() {
  debug "enter"
  local pw cnf
  if [[ -f "$ADMIN_CNF" ]]; then
    ADMIN_CMD=(mysql "--defaults-extra-file=$(native_path "$ADMIN_CNF")")
    debug "using $ADMIN_CNF"
  elif [[ "$OS" == "linux" ]] && sudo mysql -u root -e 'SELECT 1' >/dev/null 2>&1; then
    ADMIN_CMD=(sudo mysql -u root)
    debug "using sudo mysql (socket auth)"
  elif mysql --protocol=TCP -h 127.0.0.1 -u root -e 'SELECT 1' >/dev/null 2>&1; then
    ADMIN_CMD=(mysql --protocol=TCP -h 127.0.0.1 -u root)
    warn "MySQL root has NO password. Run 'mysql_secure_installation' after setup."
  else
    read -rsp "MySQL root password: " pw || die "Need the MySQL root password but could not read input. Run interactively."
    echo
    # Password goes in a 600 temp file, never on the command line.
    cnf="$(mktemp)"; TMP_FILES+=("$cnf"); chmod 600 "$cnf"
    printf '[client]\nuser=root\npassword="%s"\nhost=127.0.0.1\nprotocol=TCP\n' "${pw//\"/\\\"}" >"$cnf"
    ADMIN_CMD=(mysql "--defaults-extra-file=$(native_path "$cnf")")
    "${ADMIN_CMD[@]}" -e 'SELECT 1' >/dev/null 2>&1 || die "MySQL root login failed."
    debug "using prompted root password"
  fi
}

setup_database() {
  local db_password="$1" tables pw_sql
  debug "enter db=$DB_NAME user=$DB_APP_USER"
  pw_sql="$(sql_escape "$db_password")"
  resolve_mysql_admin

  "${ADMIN_CMD[@]}" -e "CREATE DATABASE IF NOT EXISTS $DB_NAME CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

  tables="$("${ADMIN_CMD[@]}" -N -B -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$DB_NAME';" | tr -d '\r')"
  debug "existing tables in $DB_NAME=$tables"
  if [[ "$tables" == "0" ]]; then
    log "Loading database/schema.sql ..."
    "${ADMIN_CMD[@]}" <"$SCHEMA_FILE"
  else
    log "Database already has $tables tables, schema load skipped."
  fi

  # Both host forms: JDBC uses TCP 127.0.0.1, some MySQL builds map it to 'localhost'.
  "${ADMIN_CMD[@]}" <<SQL
CREATE USER IF NOT EXISTS '$DB_APP_USER'@'localhost' IDENTIFIED BY '$pw_sql';
CREATE USER IF NOT EXISTS '$DB_APP_USER'@'127.0.0.1' IDENTIFIED BY '$pw_sql';
ALTER USER '$DB_APP_USER'@'localhost' IDENTIFIED BY '$pw_sql';
ALTER USER '$DB_APP_USER'@'127.0.0.1' IDENTIFIED BY '$pw_sql';
GRANT ALL PRIVILEGES ON $DB_NAME.* TO '$DB_APP_USER'@'localhost';
GRANT ALL PRIVILEGES ON $DB_NAME.* TO '$DB_APP_USER'@'127.0.0.1';
FLUSH PRIVILEGES;
SQL
  log "App DB user '$DB_APP_USER' ready (rights on $DB_NAME only)."
  debug "exit"
}

# ---------------------------------------------------------------- step 4: .env
load_env() {
  debug "enter file=$ENV_FILE"
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
  local key
  for key in DB_URL DB_USERNAME DB_PASSWORD JWT_SECRET; do
    [[ -n "${!key:-}" ]] || die "$key missing in .env. Delete .env and rerun setup.sh to regenerate it."
  done
  debug "exit DB_URL=$DB_URL DB_USERNAME=$DB_USERNAME (secrets hidden)"
}

# Asks for the first HR admin unless SEED_ADMIN_EMAIL / SEED_ADMIN_PASSWORD are set.
prompt_seed_admin() {
  local email="${SEED_ADMIN_EMAIL:-}" pw="${SEED_ADMIN_PASSWORD:-}" pw2
  if [[ -z "$email" || -z "$pw" ]]; then
    echo "First HR admin login (created on first start):"
  fi
  while [[ ! "$email" =~ ^[^@[:space:]]+@[^@[:space:]]+\.[^@[:space:]]+$ ]]; do
    read -rp "  HR admin email: " email || die "No input. Set SEED_ADMIN_EMAIL and SEED_ADMIN_PASSWORD, or run interactively."
  done
  while (( ${#pw} < 8 )); do
    read -rsp "  HR admin password (min 8 chars): " pw || die "No input. Set SEED_ADMIN_PASSWORD or run interactively."
    echo
    read -rsp "  Repeat password: " pw2 || die "No input."
    echo
    [[ "$pw" == "$pw2" ]] || { echo "  Passwords differ, try again."; pw=""; }
  done
  SEED_ADMIN_EMAIL="$email"
  SEED_ADMIN_PASSWORD="$pw"
  debug "seed email=$SEED_ADMIN_EMAIL (password hidden)"
}

write_env_file() {
  local file="$1" db_password="$2" jwt_secret="$3"
  debug "enter file=$file"
  (
    umask 077
    {
      echo "# Generated by setup.sh on $(date -u +%Y-%m-%dT%H:%M:%SZ). Keep private, never commit."
      echo "DB_URL=$(env_quote "jdbc:mysql://127.0.0.1:3306/$DB_NAME?serverTimezone=UTC")"
      echo "DB_USERNAME=$(env_quote "$DB_APP_USER")"
      echo "DB_PASSWORD=$(env_quote "$db_password")"
      echo "JWT_SECRET=$(env_quote "$jwt_secret")"
      echo "SEED_ADMIN_EMAIL=$(env_quote "$SEED_ADMIN_EMAIL")"
      echo "SEED_ADMIN_PASSWORD=$(env_quote "$SEED_ADMIN_PASSWORD")"
      echo "APP_LOG_LEVEL='INFO'"
    } >"$file"
  )
  chmod 600 "$file" 2>/dev/null || true
  debug "exit wrote $(wc -l <"$file") lines"
}

ensure_env_and_db() {
  debug "enter"
  if [[ -f "$ENV_FILE" ]]; then
    log ".env exists, reusing it."
    load_env
    (( RUN_ONLY )) || setup_database "$DB_PASSWORD"
  else
    (( RUN_ONLY )) && die "--run-only needs an existing .env. Run ./setup.sh once without it."
    prompt_seed_admin
    local db_password jwt_secret
    db_password="Ob1_$(gen_hex 16)"     # mixed case + digit + symbol: passes validate_password
    jwt_secret="$(gen_hex 48)"          # 96 hex chars, well above the 32 minimum
    setup_database "$db_password"
    write_env_file "$ENV_FILE" "$db_password" "$jwt_secret"
    log "Wrote .env (mode 600)."
    load_env
  fi
}

# ---------------------------------------------------------------- steps 5-7
# Runs the Maven wrapper with the given arguments from the project folder.
# Linux: ./mvnw. Windows: mvnw.cmd through cmd.exe, because the bash ./mvnw
# moves its Maven download from /tmp into ~/.m2 with `mv`, which Windows can
# refuse ("fail to move MAVEN_HOME"). mvnw.cmd downloads with PowerShell and
# needs JAVA_HOME as a Windows path. Returns the wrapper's exit code.
mvnw_run() {
  local rc=0 win_java_home
  debug "enter OS=$OS args=[$*]"
  if [[ "$OS" == "windows" ]]; then
    win_java_home="$(cygpath -w "$JAVA_HOME")"
    debug "using mvnw.cmd JAVA_HOME=$win_java_home"
    (cd "$PROJECT_DIR" && JAVA_HOME="$win_java_home" cmd.exe //c mvnw.cmd "$@") || rc=$?
  else
    debug "using ./mvnw"
    (cd "$PROJECT_DIR" && ./mvnw "$@") || rc=$?
  fi
  debug "exit rc=$rc"
  return "$rc"
}

run_tests() {
  (( SKIP_TESTS )) && { log "Tests skipped."; return 0; }
  log "Running tests (Maven wrapper: test) ..."
  mvnw_run -B test || die "Tests failed. Fix them or rerun with --skip-tests."
}

build_jar() {
  if (( RUN_ONLY )) && [[ -f "$JAR_FILE" ]]; then
    log "Jar exists, build skipped."; return 0
  fi
  log "Building jar ..."
  mvnw_run -B -q -DskipTests package || die "Build failed."
  [[ -f "$JAR_FILE" ]] || die "Build finished but $JAR_FILE is missing."
  debug "jar size=$(wc -c <"$JAR_FILE") bytes"
}

run_app() {
  log "Starting app: http://localhost:${PORT:-8080}  (Ctrl+C to stop)"
  log "Sign in as ${SEED_ADMIN_EMAIL:-<HR admin from .env>}"
  cleanup   # exec skips the EXIT trap, so remove temp files now
  cd "$PROJECT_DIR"
  exec "$JAVA_HOME/bin/java" -jar "$(native_path "$JAR_FILE")"
}

main() {
  parse_args "$@"
  OS="$(detect_os)"
  ARCH="$(detect_arch)"
  log "Platform: $OS/$ARCH  Project: $PROJECT_DIR"
  [[ -f "$SCHEMA_FILE" ]] || die "database/schema.sql not found. Run this script from the project folder."

  ensure_java
  ensure_mysql
  ensure_env_and_db
  run_tests
  build_jar
  run_app
}

# Run only when executed, not when sourced (setup_test.sh sources it).
if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
  main "$@"
fi
