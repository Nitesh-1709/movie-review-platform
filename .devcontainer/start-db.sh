#!/usr/bin/env bash
# Starts the database server if it is not running yet (used on every codespace start).
set -e
if ! sudo mysqladmin ping --silent >/dev/null 2>&1; then
  sudo service mariadb start >/dev/null
fi
for i in $(seq 1 30); do
  sudo mysqladmin ping --silent >/dev/null 2>&1 && exit 0
  sleep 1
done
echo "Database server did not start." >&2
exit 1
