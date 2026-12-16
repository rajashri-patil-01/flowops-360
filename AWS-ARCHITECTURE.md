# FlowOps 360 — AWS Cloud Architecture

```
                         +-----------------------------+
                         |   Amazon Route 53 (DNS)     |
                         +--------------+--------------+
                                        | HTTPS (ACM TLS)
                         +--------------+--------------+
                         | Application Load Balancer   |
                         |  - /api/* -> ECS Backend    |
                         |  - /*     -> CloudFront/S3  |
                         +------+---------------+------+
                                |               |
          +---------------------+               +-----------------------+
          v                                                             v
+----------------------------------------+             +--------------------------------+
| Amazon ECS Fargate (Private Subnets)   |             | S3 + CloudFront (React SPA)    |
|  - flowops360-backend (8080)           |             | Invoice PDFs -> Private S3     |
|  - flowops360-analytics sidecar (8000) |             | KMS Encrypted Bucket           |
+----+------------------+----------------+             +--------------------------------+
     |                  |                  \
     v                  v                   v
+-----------+   +---------------+   +--------------------+
| Amazon RDS|   | ElastiCache   |   | Amazon MQ          |
| MySQL 8.0 |   | Redis 7       |   | (RabbitMQ Broker)  |
| Multi-AZ  |   | Cluster       |   | TLS AMQPS          |
+-----------+   +---------------+   +--------------------+

Cross-cutting: AWS Secrets Manager | Amazon ECR | CloudWatch Logs & Alarms | IAM Least-Privilege Roles
```

## Core AWS Artifacts in Repository
- **ECS Task Definition**: [`ops/aws/ecs-task-definition.json`](ops/aws/ecs-task-definition.json) — runs `flowops360-backend` (essential) and `flowops360-analytics` sidecar on Fargate with secrets injected strictly from **AWS Secrets Manager** (`arn:aws:secretsmanager:...:secret:flowops360/prod:*`) and structured JSON logs shipped to **CloudWatch Logs**.
- **Deployment Helper**: [`ops/aws/deploy-aws.sh`](ops/aws/deploy-aws.sh) — logs into Amazon ECR, pushes commit-tagged images (`backend`, `frontend`, `python-analytics`), and forces a zero-downtime rolling update on ECS (`aws ecs wait services-stable`).
- **Automated Backup Script**: [`ops/aws/backup-mysql.sh`](ops/aws/backup-mysql.sh) — creates single-transaction InnoDB compressed dumps and ships them with `aws:kms` encryption to S3.

## Non-Production Cost Safeguard
No live AWS resources are provisioned or billed automatically from this repository. `deploy-aws-ecs` in CI/CD requires explicit opt-in via GitHub repository variable `AWS_DEPLOY_ENABLED=true`, an OIDC deployment IAM role (`AWS_DEPLOY_ROLE_ARN`), and manual infrastructure provisioning confirmation.
