# Scripts — Merchant Corp

Utilidades locales para el entorno **DEV**. En produccion real estos pasos los ejecuta **CI/CD** (GitHub Actions), no el desarrollador.

| Script | Uso empresarial equivalente |
|--------|----------------------------|
| `setup-aws-profile.cmd` | Onboarding: credenciales CLI del desarrollador |
| `deploy-dev.cmd` | Pipeline stage: build + push + deploy ECS a DEV |
| `deploy-eks-dev.cmd` | Etapa 12: build + push + deploy EKS a DEV |
| `teardown-dev.cmd` | Destruir entorno DEV ECS/RDS/ALB/IAM/ECR (sin interaccion) |
| `teardown-eks-dev.cmd` | Destruir solo cluster EKS (sin interaccion) |
| `teardown-all-dev.cmd` | Apagar todo DEV: EKS + ECS/RDS/Lambda/S3/IAM/ECR (sin interaccion) |
| `push-github.cmd` | Subir repo a GitHub (maocaja/merchant-ai-assistant-lab) |
| `sync-rag-docs-dev.cmd` | Job ops: actualizar docs RAG en S3 sin rebuild |

Nombres de infraestructura: ver `infra/env/dev.cmd` (fuente unica de verdad).

Runbook: [docs/runbooks/deploy-dev.md](../docs/runbooks/deploy-dev.md)
