#!/usr/bin/env bash
set -euo pipefail

# Logical MySQL 8 consistent backup (single-transaction, zero table locks on InnoDB)
: "${DB_HOST:?DB_HOST is required}"
: "${DB_USER:?DB_USER is required}"
: "${DB_PASSWORD:?DB_PASSWORD is required}"
DB_NAME="${DB_NAME:-flowops360}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
RETENTION_DAYS="${RETENTION_DAYS:-30}"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/${DB_NAME}_${TIMESTAMP}.sql.gz"

mkdir -p "${BACKUP_DIR}"

echo "Starting consistent InnoDB backup of ${DB_NAME} from ${DB_HOST}..."
MYSQL_PWD="${DB_PASSWORD}" mysqldump \
  --host="${DB_HOST}" \
  --user="${DB_USER}" \
  --single-transaction \
  --routines \
  --triggers \
  --set-gtid-purged=OFF \
  "${DB_NAME}" | gzip > "${OUT_FILE}"

echo "Backup written to ${OUT_FILE}"

if [[ -n "${S3_BACKUP_BUCKET:-}" ]]; then
  echo "Uploading encrypted backup to s3://${S3_BACKUP_BUCKET}/mysql/${DB_NAME}_${TIMESTAMP}.sql.gz..."
  aws s3 cp "${OUT_FILE}" "s3://${S3_BACKUP_BUCKET}/mysql/${DB_NAME}_${TIMESTAMP}.sql.gz" \
    --sse aws:kms
fi

echo "Pruning local backups older than ${RETENTION_DAYS} days..."
find "${BACKUP_DIR}" -name "${DB_NAME}_*.sql.gz" -type f -mtime +"${RETENTION_DAYS}" -delete
