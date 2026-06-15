# ETAPA 11 — ALB + RDS (URL estable y trazas persistentes)

Pasa de IP publica fragil a **Application Load Balancer** con DNS estable y **PostgreSQL RDS** para trazas del agente.

## Que aprendes

| Servicio | Rol en esta etapa |
|----------|-------------------|
| **ALB** | URL estable, health checks, punto unico de entrada HTTP |
| **Target Group** | Registra tasks ECS Fargate (tipo `ip`) |
| **RDS PostgreSQL** | Persistencia de `agent_traces` entre reinicios |
| **Security Groups** | Capas: Internet→ALB→ECS→RDS |

## Arquitectura

```
Postman / Lambda
        |
        v
ALB (DNS estable)
        |
        v
ECS Fargate (perfiles aws,bedrock)
        |
        +-- RDS PostgreSQL (trazas)
        +-- S3 (RAG)
        +-- Bedrock (LLM)
        +-- Secrets Manager
```

## Desplegar

```powershell
cd scripts
.\deploy-dev.cmd
```

El paso 7 crea RDS (~5-10 min la primera vez) y ALB via `setup-alb-rds.ps1`.

## Probar en Postman

Usa la URL del ALB (no la IP):

```
GET  http://ALB_DNS/actuator/health
POST http://ALB_DNS/chat
GET  http://ALB_DNS/agent-traces/{conversationId}
```

### Prueba de persistencia (clave)

1. `POST /chat` con cualquier mensaje → copia `conversationId`
2. `GET /agent-traces/{conversationId}` → debe existir
3. Fuerza redeploy ECS:
   ```powershell
   aws ecs update-service --cluster merchant-agent-dev --service merchant-agent --force-new-deployment --profile merchant --region us-east-1
   ```
4. Espera 2-3 min
5. Repite `GET /agent-traces/{conversationId}` → **la traza sigue existiendo** (antes se perdia)

### Health con base de datos

```json
GET /actuator/health
```

Esperado: `"db": { "status": "UP" }`

## Recursos DEV

| Recurso | Nombre |
|---------|--------|
| ALB | `merchant-agent-dev-alb` |
| Target group | `merchant-agent-dev-tg` |
| RDS | `merchant-agent-dev-db` |
| DB | `merchant_agent` |

## Consola AWS

- **EC2 → Load Balancers** → `merchant-agent-dev-alb`
- **RDS → Databases** → `merchant-agent-dev-db`
- **ECS** → cluster `merchant-agent-dev` (service detras del ALB)

## Costes

| Recurso | ~Coste |
|---------|--------|
| ALB | ~$16/mes |
| RDS db.t4g.micro | ~$15/mes |

Apaga con `teardown-dev.cmd` al terminar.

## Siguiente etapa

**Etapa 12:** EKS (Kubernetes en AWS) — ver [README_ETAPA12.md](README_ETAPA12.md).
