# FlowOps 360 — Docker & Container Deployment Guide

## 1. Container Images
- **`backend/Dockerfile`**: Multi-stage build (`maven:3.9.9-eclipse-temurin-21-alpine` -> `eclipse-temurin:21-jre-alpine`), runs as non-root `flowops` user, exposes `8080`, healthcheck against `/actuator/health`.
- **`frontend/Dockerfile`**: Multi-stage build (`node:22-alpine` Vite production bundle -> `nginx:1.27-alpine`), SPA fallback (`try_files $uri $uri/ /index.html`), 1-year immutable asset caching, `/healthz` probe.
- **`python-analytics/Dockerfile`**: Slim `python:3.12-slim` image, non-root `analytics` user, 2 Uvicorn workers on port `8000`, healthcheck against `/health`.
- **`ops/nginx/nginx.conf`**: Edge reverse proxy routing `/api/` and `/actuator/health` to `backend:8080` and `/` to `frontend:80`, with `server_tokens off`, `client_max_body_size 5m`, gzip compression, and security headers.

## 2. Environment Setup
1. Copy the template:
   ```bash
   cp .env.example .env
   ```
2. Replace every placeholder in `.env` (`DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, `JWT_SECRET`, `PAYMENT_WEBHOOK_SECRET`, `ANALYTICS_INTERNAL_KEY`, and for prod `REDIS_PASSWORD`, `GRAFANA_ADMIN_PASSWORD`). Never commit `.env`.

## 3. Running Locally (Development Stack)
```bash
docker compose up -d --build
```
Services started (`docker-compose.yml`):
- `mysql:8.0` (persistent volume `mysql_data`, port `3306`)
- `redis:7.4-alpine` (persistent volume `redis_data`, port `6379`)
- `rabbitmq:3.13-management-alpine` (persistent volume `rabbitmq_data`, AMQP `5672`, management UI `15672`)
- `python-analytics` (port `8000`)
- `backend` (Spring Boot `8080`, waits for healthy MySQL/Redis/RabbitMQ/Analytics)
- `frontend` (React SPA internal `80`)
- `nginx` (Unified ingress on `http://localhost`)

## 4. Production Stack (`docker-compose.prod.yml`)
Starts hardened `prod` profile containers + Redis authentication + Prometheus (`127.0.0.1:9090`) + Grafana (`127.0.0.1:3000`):
```bash
docker compose -f docker-compose.prod.yml up -d --build
```

> **Note:** Docker CLI was not installed on the local build workstation during verification; Dockerfiles and Compose manifests were authored cleanly and are built/validated in GitHub Actions (`.github/workflows/ci-cd.yml`).
