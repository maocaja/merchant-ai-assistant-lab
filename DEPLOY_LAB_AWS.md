# Despliegue AWS — Merchant Corp

> **Actualizado:** el lab usa convenciones empresariales. Ver [README_ETAPA8.md](README_ETAPA8.md) y [docs/runbooks/deploy-dev.md](docs/runbooks/deploy-dev.md).

## Comandos

```powershell
cd scripts
.\setup-aws-profile.cmd   # una vez
.\deploy-dev.cmd          # desplegar DEV
.\teardown-dev.cmd        # apagar DEV
```

## Arquitectura DEV

S3 (RAG) + ECR + ECS Fargate + CloudWatch + IAM roles.

Documentacion completa de arquitectura: [README_AWS.md](README_AWS.md)
