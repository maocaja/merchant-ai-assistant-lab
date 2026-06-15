# Runbook — Deploy entorno DEV

**Servicio:** merchant-agent  
**Entorno:** dev  
**Region:** us-east-1  
**Owner:** Platform / AI team

## Pre-requisitos

- AWS CLI + perfil `merchant` (`scripts/setup-aws-profile.cmd`)
- Docker Desktop running
- Permisos IAM: ECR, ECS, S3, EC2 (SG), CloudWatch, IAM (roles), Secrets Manager, Bedrock
- Modelo Bedrock habilitado en consola: `amazon.nova-lite-v1:0` (us-east-1)

## Desplegar

```powershell
cd scripts
.\deploy-dev.cmd
```

## Verificar

```powershell
# Health
Invoke-RestMethod http://IP:8080/actuator/health

# RAG
Invoke-RestMethod -Method POST http://IP:8080/chat `
  -ContentType "application/json" `
  -Body '{"merchantId":"m-001","message":"Como funcionan las devoluciones?"}'

# LLM (Bedrock) — mensaje sin keyword exacta
Invoke-RestMethod -Method POST http://IP:8080/chat `
  -ContentType "application/json" `
  -Body '{"merchantId":"m-001","message":"Cuanto facture hoy?"}'

# Logs
aws logs tail /ecs/merchant-agent-dev --follow --profile merchant --region us-east-1
```

## Actualizar solo documentos RAG

```powershell
.\sync-rag-docs-dev.cmd
aws ecs update-service --cluster merchant-agent-dev --service merchant-agent --force-new-deployment --profile merchant --region us-east-1
```

## Apagar entorno DEV

```powershell
.\teardown-dev.cmd
```

## Recursos creados

| Recurso | Nombre |
|---------|--------|
| S3 | `merchant-corp-rag-docs-dev-ACCOUNT` |
| ECR | `merchant-agent-service:dev` |
| ECS cluster | `merchant-agent-dev` |
| ECS service | `merchant-agent` |
| Log group | `/ecs/merchant-agent-dev` |
| Execution role | `merchant-agent-dev-execution-role` |
| Task role | `merchant-agent-dev-task-role` |
| Secret | `merchant-agent-dev/app-config` |
| Bedrock model | `amazon.nova-lite-v1:0` |
| Lambda | `merchant-agent-dev-rag-sync` |
| RAG reload | `POST /internal/rag/reload` (token interno) |

## Consola AWS

Region: **us-east-1** (N. Virginia)
