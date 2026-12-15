#!/usr/bin/env bash
# Linux / macOS / GitHub Codespaces launcher (Windows uses run.local.bat).
#   bash run.sh         -> start the application
#   bash run.sh test    -> run the automated tests (TestRunner)
# Database login comes from DB_USER / DB_PASSWORD (set automatically in Codespaces).
set -e
cd "$(dirname "$0")"

if [ -z "$DB_USER" ] || [ -z "${DB_PASSWORD+x}" ]; then
  echo "Set DB_USER and DB_PASSWORD first, for example:"
  echo "  export DB_USER=root DB_PASSWORD=your-mysql-password"
  exit 1
fi

# Make sure the database is running when inside the codespace.
if [ -f .devcontainer/start-db.sh ] && command -v mariadb >/dev/null 2>&1; then
  bash .devcontainer/start-db.sh
fi

mkdir -p out
javac -encoding UTF-8 -cp "lib/mysql-connector-j-9.7.0.jar" -d out src/*.java

MAIN_CLASS=Main
if [ "$1" = "test" ]; then
  MAIN_CLASS=TestRunner
fi
java -cp "out:lib/mysql-connector-j-9.7.0.jar" "$MAIN_CLASS"
