#!/usr/bin/env bash
set -euo pipefail

# Non-destructive deployment helper executed only after CI passes and operator approval.
: "${AWS_REGION:?AWS_REGION is required}"
: "${ECR_REGISTRY:?ECR_REGISTRY is required}"
: "${IMAGE_TAG:?IMAGE_TAG is required}"
ECS_CLUSTER="${ECS_CLUSTER:-flowops360-prod}"
ECS_SERVICE="${ECS_SERVICE:-flowops360-backend-svc}"

echo "[1/5] Logging into Amazon ECR (${ECR_REGISTRY})..."
aws ecr get-login-password --region "${AWS_REGION}" | docker login --username AWS --password-stdin "${ECR_REGISTRY}"

echo "[2/5] Building and pushing Docker images (tag=${IMAGE_TAG})..."
docker build -t "${ECR_REGISTRY}/flowops360-backend:${IMAGE_TAG}" ./backend
docker build -t "${ECR_REGISTRY}/flowops360-frontend:${IMAGE_TAG}" ./frontend
docker build -t "${ECR_REGISTRY}/flowops360-analytics:${IMAGE_TAG}" ./python-analytics

docker push "${ECR_REGISTRY}/flowops360-backend:${IMAGE_TAG}"
docker push "${ECR_REGISTRY}/flowops360-frontend:${IMAGE_TAG}"
docker push "${ECR_REGISTRY}/flowops360-analytics:${IMAGE_TAG}"

echo "[3/5] Rolling ECS backend + analytics sidecar (${ECS_CLUSTER}/${ECS_SERVICE})..."
aws ecs update-service \
  --region "${AWS_REGION}" \
  --cluster "${ECS_CLUSTER}" \
  --service "${ECS_SERVICE}" \
  --force-new-deployment

if [[ -n "${ECS_FRONTEND_SERVICE:-}" ]]; then
  echo "[3b/5] Rolling ECS frontend service (${ECS_FRONTEND_SERVICE})..."
  aws ecs update-service \
    --region "${AWS_REGION}" \
    --cluster "${ECS_CLUSTER}" \
    --service "${ECS_FRONTEND_SERVICE}" \
    --force-new-deployment
fi

if [[ -n "${S3_FRONTEND_BUCKET:-}" ]]; then
  echo "[4/5] Building & syncing React SPA bundle to s3://${S3_FRONTEND_BUCKET}..."
  (cd frontend && npm ci && VITE_API_BASE_URL="${VITE_API_BASE_URL:-/api/v1}" npm run build)
  aws s3 sync ./frontend/dist "s3://${S3_FRONTEND_BUCKET}" --delete \
    --cache-control "public,max-age=31536000,immutable" --exclude "index.html"
  aws s3 cp ./frontend/dist/index.html "s3://${S3_FRONTEND_BUCKET}/index.html" \
    --cache-control "no-cache,no-store,must-revalidate"
  if [[ -n "${CLOUDFRONT_DISTRIBUTION_ID:-}" ]]; then
    aws cloudfront create-invalidation \
      --distribution-id "${CLOUDFRONT_DISTRIBUTION_ID}" \
      --paths "/index.html" "/*"
  fi
fi

echo "[5/5] Waiting for ECS service stabilization..."
aws ecs wait services-stable \
  --region "${AWS_REGION}" \
  --cluster "${ECS_CLUSTER}" \
  --services "${ECS_SERVICE}"

echo "Deployment completed cleanly."
