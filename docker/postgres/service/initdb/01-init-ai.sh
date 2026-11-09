#!/bin/bash
set -e

# The entrypoint sources this file on first initialization; POSTGRES_DB already exists.
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
SELECT 'CREATE DATABASE quick_ai_local'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'quick_ai_local')\gexec
SQL

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname quick_ai_local <<'SQL'
CREATE EXTENSION IF NOT EXISTS vector;
SQL
