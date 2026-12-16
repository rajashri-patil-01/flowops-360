# FlowOps 360 — Backup, Recovery & Disaster Recovery Plan

## 1. MySQL 8 Automated Backup Strategy
- **Logical Consistent Backups**: Execute [`ops/aws/backup-mysql.sh`](ops/aws/backup-mysql.sh) via scheduled cron / AWS EventBridge ECS task:
  - Uses `mysqldump --single-transaction --routines --triggers` so InnoDB transactional reads do not acquire global table locks.
  - Compresses output with `gzip` and optionally uploads to a KMS-encrypted S3 bucket (`S3_BACKUP_BUCKET`).
  - Prunes local snapshots older than `RETENTION_DAYS` (default `30` days).
- **Managed RDS Snapshots**: In AWS RDS Multi-AZ deployments, enable automated daily snapshots (`7–35` days retention) plus Point-In-Time Recovery (`binlog` / 5-minute RPO).

## 2. Database Restore Procedure
1. **Provision or isolate target schema** (never overwrite production directly without a safety snapshot):
   ```bash
   gunzip -c backups/flowops360_YYYYMMDDTHHMMSSZ.sql.gz | \
     MYSQL_PWD="${DB_PASSWORD}" mysql -h "${DB_HOST}" -u "${DB_USER}" "${DB_NAME}"
   ```
2. Start backend with `SPRING_PROFILES_ACTIVE=prod`; Flyway verifies `flyway_schema_history` checksums and replays any pending migrations cleanly.
3. Verify `/actuator/health` returns `UP` before re-attaching load balancer traffic.

## 3. Flyway Migration Rollback Strategy
- FlowOps 360 uses forward-only versioned Flyway SQL migrations (`V1`–`V8`) so destructive column drops are never needed mid-deployment.
- If a release fails health checks:
  1. Roll ECS service back to the previous immutable Docker image tag (`IMAGE_TAG=<prev_sha>`).
  2. Restore pre-deployment RDS snapshot if a schema incompatibility occurred, or apply a compensating `V<N+1>` migration.

## 4. Data Retention Policy
- Financial tables (`payments`, `refunds`, `invoices`, `credit_notes`, `reconciliation_records`), `audit_logs`, and `login_attempts` are append-only/immutable for compliance (`>= 7` years archived to cold S3 Glacier storage if pruned online).
- Outbox processed rows (`PUBLISHED`) and expired `refresh_tokens` / `password_reset_tokens` can be archived safely after 30 days.
