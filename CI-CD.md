# FlowOps 360 — CI/CD Pipeline Architecture

Pipeline definition: [`.github/workflows/ci-cd.yml`](.github/workflows/ci-cd.yml)

## Workflow Stages
1. **`backend-build-and-test`**:
   - Sets up Java 21 (Temurin) with Maven caching.
   - Runs `./mvnw -B clean test` (unit + Spring Boot integration + Testcontainers suites).
   - Packages executable JAR (`./mvnw -B package -DskipTests`) and uploads artifact.
2. **`frontend-build-and-test`**:
   - Sets up Node 22 with npm cache.
   - Runs `npm ci`, `npm test` (Vitest + React Testing Library), and `npm run build` (code-split Vite dist).
3. **`python-analytics-test`**:
   - Sets up Python 3.12, installs `requirements.txt`, executes `pytest -v`.
4. **`security-scan`** (depends on all 3 build/test jobs):
   - Runs `npm audit --audit-level=high` on frontend dependencies.
   - Runs Trivy filesystem vulnerability scan (`HIGH,CRITICAL`) across repository source and dependency manifests.
5. **`docker-image-build`** (depends on `security-scan` + all test jobs):
   - Builds Docker images for `backend`, `frontend`, and `python-analytics` tagged with `${{ github.sha }}`.
6. **`deploy-aws-ecs`** (gated strictly to `main` branch pushes when `vars.AWS_DEPLOY_ENABLED == 'true'`):
   - Authenticates using passwordless AWS OIDC (`aws-actions/configure-aws-credentials@v4`).
   - Executes `ops/aws/deploy-aws.sh` to push ECR images and perform an ECS rolling deployment.
