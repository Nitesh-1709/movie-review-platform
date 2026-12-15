#!/usr/bin/env bash
# One-time setup for GitHub Codespaces: install MariaDB (MySQL-compatible), create the
# database from database.sql, load the demo data and create the app's database user.
set -e
cd "$(dirname "$0")/.."

echo ">> Installing the database server..."
sudo apt-get update -qq
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq mariadb-server >/dev/null

bash .devcontainer/start-db.sh

echo ">> Creating tables and sample movies (database.sql)..."
sudo mysql < database.sql
echo ">> Loading demo users and reviews (demo_seed.sql)..."
sudo mysql < demo_seed.sql

echo ">> Creating the app's database login..."
sudo mysql -e "CREATE USER IF NOT EXISTS '${DB_USER:-movieapp}'@'localhost' IDENTIFIED BY '${DB_PASSWORD:-movieapp}';
               GRANT ALL PRIVILEGES ON movie_review_db.* TO '${DB_USER:-movieapp}'@'localhost';
               FLUSH PRIVILEGES;"

echo ">> Compiling..."
mkdir -p out
javac -encoding UTF-8 -cp "lib/mysql-connector-j-9.7.0.jar" -d out src/*.java

echo ">> Setup complete. Start the app with:  bash run.sh"
