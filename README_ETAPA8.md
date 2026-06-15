# ETAPA 8 — S3 + despliegue estilo empresa (entorno DEV)

Documentos RAG en **S3**, app en **ECS Fargate**, convenciones de nombres empresariales.

## Estructura del repo (empresa)

```
merchant-ai-assistant/
├── infra/
│   ├── env/
│   │   └── dev.cmd              # Nombres de recursos DEV (single source of truth)
│   └── ecs/
│       └── task-definition-dev.json
├── scripts/
│   ├── setup-aws-profile.cmd    # Onboarding desarrollador
│   ├── deploy-dev.cmd           # Deploy completo a DEV
│   ├── teardown-dev.cmd         # Destruir DEV
│   └── sync-rag-docs-dev.cmd    # Ops: actualizar docs sin rebuild
├── docs/runbooks/
│   └── deploy-dev.md            # Procedimiento operativo
└── src/...                      # Aplicacion (S3RagDocumentSyncService)
```

## Nomenclatura empresarial

| Concepto | Valor DEV |
|----------|-----------|
| Entorno | `dev` |
| Cluster ECS | `merchant-agent-dev` |
| Servicio ECS | `merchant-agent` |
| Bucket S3 | `merchant-corp-rag-docs-dev-ACCOUNT` |
| Imagen ECR | `merchant-agent-service:dev` |
| Logs | `/ecs/merchant-agent-dev` |
| Task role | `merchant-agent-dev-task-role` |

En **staging** y **prod** se repite el patron con `infra/env/staging.cmd`, `infra/env/prod.cmd`.

## Desplegar

```powershell
cd scripts
.\deploy-dev.cmd
```

## Apagar

```powershell
.\teardown-dev.cmd
```

## Guia de estudio — que debes entender

### 1. Separacion por entornos
Mismo servicio, distintos recursos: `merchant-agent-dev` vs `merchant-agent-prod`. Evita mezclar datos y permisos.

### 2. Infra como codigo (primer paso)
`infra/env/dev.cmd` centraliza nombres. En empresa evoluciona a **Terraform/CDK**.

### 3. S3 para datos, no para codigo
Los `.md` de RAG viven en S3. La app los sincroniza al arranque. Cambias docs sin rebuild.

### 4. Task role vs execution role
- **Execution role:** ECS descarga imagen y escribe logs.
- **Task role:** la aplicacion lee S3. Principio de minimo privilegio.

### 5. Runbook
`docs/runbooks/deploy-dev.md` documenta el procedimiento. En empresa: quien despliega, como verificar, como rollback.

### 6. Scripts vs CI/CD
Hoy ejecutas `deploy-dev.cmd` manualmente. En empresa el mismo flujo vive en GitHub Actions tras `git push`.

### Preguntas de entrevista

1. Como nombrarias recursos en dev vs prod?
2. Por que los documentos RAG van en S3?
3. Diferencia entre execution role y task role en ECS?
4. Como actualizarias docs RAG sin redeploy de codigo?
5. Que cambiaria al pasar de scripts manuales a CI/CD?

## Aprendizajes acumulados

Ver [docs/APRENDIZAJES_Y_HALAZGOS.md](docs/APRENDIZAJES_Y_HALAZGOS.md) — errores reales, conceptos y preguntas de entrevista.

## Proxima etapa

**Etapa 9 — Secrets Manager + Bedrock**
