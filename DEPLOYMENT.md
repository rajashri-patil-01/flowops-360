# FlowOps 360 — End-to-End Deployment Runbook

## 1. Prerequisites
- Java 21 (Temurin / JDK 21+)
- Node.js 20+ / 22 LTS
- Python 3.11+ / 3.12+
- MySQL 8.0, Redis 7, RabbitMQ 3.13 (or Docker Compose)

## 2. Environment Configuration
1. Copy `.env.example` to `.env` and populate strong secrets (`>= 32` byte `JWT_SECRET`, `PAYMENT_WEBHOOK_SECRET`, `ANALYTICS_INTERNAL_KEY`, database & broker passwords).
2. Confirm `SPRING_PROFILES_ACTIVE=prod` and `flowops.security.expose-dev-reset-token=false` in production (already default in base & prod configs).

## 3. Running Without Docker (Local / Bare-Metal)
### Backend (Spring Boot 3.4)
```powershell
cd backend
.\mvnw.cmd clean package -DskipTests
java -jar target/flowops360-backend-1.0.0.jar
```
### Python Analytics Service (FastAPI)
```powershell
cd python-analytics
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000
```
### Frontend (React + Vite)
```powershell
cd frontend
npm ci
npm run build   # outputs static dist/ for Nginx or CDN
```

## 4. Health Checks & Monitoring
- Core readiness: `GET /actuator/health` (includes DB, Redis, RabbitMQ, and `pythonAnalytics` optional sidecar indicator reporting `UNKNOWN` rather than taking core API `DOWN` if AI sidecar is offline).
- Prometheus scrape config: [`ops/monitoring/prometheus.yml`](ops/monitoring/prometheus.yml) scraping `/actuator/prometheus`.
- Grafana dashboard: import [`ops/monitoring/grafana-dashboard.json`](ops/monitoring/grafana-dashboard.json).

## 5. Production Rollout Checklist
- [ ] All CI jobs green (backend, frontend, python tests, Trivy/npm audit, Docker build)
- [ ] Pre-deploy MySQL backup captured (`ops/aws/backup-mysql.sh`)
- [ ] Environment secrets verified in AWS Secrets Manager (`ops/aws/ecs-task-definition.json`)
- [ ] Rolling ECS deployment executed via OIDC (`ops/aws/deploy-aws.sh`)
- [ ] Smoke check against `/actuator/health` and `/api/v1/auth/login`
