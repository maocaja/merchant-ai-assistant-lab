# Infraestructura — Merchant Corp

Configuracion de despliegue por entorno. En empresa madura esto seria **Terraform** o **AWS CDK**.

| Ruta | Proposito |
|------|-----------|
| `env/dev.cmd` | Nombres de recursos DEV (single source of truth) |
| `ecs/task-definition-dev.json` | Plantilla ECS Fargate |
| `eks/` | Manifiestos Kubernetes (Etapa 12) |

Futuro: `env/staging.cmd`, `env/prod.cmd`, modulos Terraform.
