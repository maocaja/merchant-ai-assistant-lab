# Despliegue mínimo en AWS — Merchant AI Assistant Lab

Guía educativa para contenerizar el agente y desplegarlo en AWS sin Terraform (por ahora).

## Arquitectura AWS objetivo

```
Internet
   │
   ▼
┌─────────────────┐
│  ALB / API GW   │  ← expone POST /chat, GET /health, GET /agent-traces/{id}
└────────┬────────┘
         │
         ▼
┌─────────────────┐     ┌──────────────────┐
│  ECS Fargate    │────▶│ Secrets Manager  │  OPENAI_API_KEY, DB password
│  Agent Service  │     └──────────────────┘
│  (contenedor)   │
└────────┬────────┘     ┌──────────────────┐
         │              │ CloudWatch Logs  │  logs JSON estructurados
         ├─────────────▶└──────────────────┘
         │
         ├─────────────▶ ECR (imagen Docker)
         │
         ├─────────────▶ S3 (docs RAG: devoluciones, abonos, datafono)
         │
         └─────────────▶ RDS PostgreSQL (opcional, trazas persistentes)
```

### Qué resuelve cada servicio

| Servicio AWS | Rol en este agente |
|---|---|
| **ECR** | Almacena la imagen Docker del Agent Service |
| **ECS Fargate** | Ejecuta el contenedor sin administrar servidores |
| **ALB** | Balanceador HTTP, health checks, TLS, routing a `/chat` |
| **API Gateway** | Alternativa serverless al ALB si el tráfico es bajo y quieres throttling |
| **CloudWatch Logs** | Centraliza logs JSON (`correlationId`, `conversationId`, intents) |
| **Secrets Manager** | Guarda `OPENAI_API_KEY` y credenciales RDS fuera del código |
| **S3** | Bucket con documentos RAG (sync al contenedor o lectura directa futura) |
| **RDS PostgreSQL** | Persistencia real de `AgentTrace` (opcional; hoy in-memory) |

---

## Requisitos locales

- Docker + Docker Compose
- Java 21 y Maven (solo si compilas fuera del contenedor)
- Cuenta AWS con permisos para ECR, ECS, IAM, CloudWatch, Secrets Manager

---

## 1. Construir y probar localmente con Docker

### Solo la app (sin Postgres)

```bash
docker build -t merchant-agent-service:local .
docker run --rm -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=default \
  -e MERCHANT_AI_ENABLED=false \
  merchant-agent-service:local
```

### App + PostgreSQL (perfil `aws`)

```bash
cp .env.example .env
# Edita OPENAI_API_KEY si quieres probar LLM

docker compose up --build
```

Verificar:

```bash
curl http://localhost:8080/actuator/health
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: application/json" \
  -d '{"merchantId":"merchant-001","message":"¿Cuánto vendí hoy?"}'
```

---

## 2. Construir imagen para AWS

```bash
export AWS_REGION=us-east-1
export AWS_ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
export ECR_REPOSITORY=merchant-agent-service

docker build -t $ECR_REPOSITORY:latest .
```

---

## 3. Subir imagen a ECR

```bash
aws ecr create-repository --repository-name $ECR_REPOSITORY --region $AWS_REGION 2>/dev/null || true

aws ecr get-login-password --region $AWS_REGION \
  | docker login --username AWS --password-stdin $AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com

docker tag $ECR_REPOSITORY:latest \
  $AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com/$ECR_REPOSITORY:latest

docker push $AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com/$ECR_REPOSITORY:latest
```

---

## 4. Crear ECS Task Definition

Usa el ejemplo en [`ecs-task-definition.example.json`](ecs-task-definition.example.json):

1. Reemplaza `ACCOUNT_ID`, `REGION`, `RDS_ENDPOINT`.
2. Crea secretos en Secrets Manager:
   - `merchant/openai-api-key` → valor de OpenAI
   - `merchant/db-password` → password RDS (si usas RDS)
3. Crea log group: `aws logs create-log-group --log-group-name /ecs/merchant-agent-service`
4. Registra la task:

```bash
aws ecs register-task-definition --cli-input-json file://ecs-task-definition.example.json
```

5. Crea cluster ECS, servicio Fargate, target group ALB en puerto 8080, security groups (ALB → ECS solo 8080).

**Health check ALB:** `GET /actuator/health`  
**Health check contenedor:** definido en task definition (curl a Actuator)

---

## 5. Variables de entorno requeridas

| Variable | Obligatoria | Descripción |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Sí (AWS) | `aws` |
| `OPENAI_API_KEY` | Si `MERCHANT_AI_ENABLED=true` | API key OpenAI (Secrets Manager) |
| `MERCHANT_AI_ENABLED` | No | `true` / `false` (default `false`) |
| `DATABASE_URL` | Sí (perfil aws) | JDBC URL PostgreSQL |
| `DATABASE_USERNAME` | Sí (perfil aws) | Usuario DB |
| `DATABASE_PASSWORD` | Sí (perfil aws) | Password DB (Secrets Manager) |
| `MERCHANT_RAG_DOCS_PATH` | No | Ruta docs en contenedor (`/app/docs`) |
| `MERCHANT_PARALLEL_TOOL_TIMEOUT_MS` | No | Timeout tools paralelas |
| `PORT` | No | Puerto HTTP (default `8080`) |

Copia local: [`.env.example`](.env.example)

---

## 6. Logs en CloudWatch

Con `awslogs` driver (ver task definition):

1. Consola AWS → CloudWatch → Log groups → `/ecs/merchant-agent-service`
2. Filtra por `conversationId` o `correlationId` en el JSON estructurado
3. Busca eventos `agent_chat_completed` para auditoría del agente

Ejemplo Insights:

```
fields @timestamp, conversationId, intent, source, status
| filter @message like /agent_chat_completed/
| sort @timestamp desc
| limit 50
```

---

## 7. S3 para documentos RAG

**Implementado (Etapa 8 — entorno DEV):**

- Bucket: `merchant-corp-rag-docs-dev-ACCOUNT`
- Sync al arranque: `S3RagDocumentSyncService`
- Deploy: `scripts/deploy-dev.cmd` | Runbook: `docs/runbooks/deploy-dev.md`

**Flujo:**

1. `sync-rag-docs-dev.cmd` o deploy sube `docs/*.md` a S3.
2. ECS arranca con task role que puede leer el bucket.
3. La app descarga `.md` a `/app/docs` e ingiere RAG.

---

## 8. RDS PostgreSQL (opcional)

Hoy `AgentTrace` usa repositorio in-memory. RDS prepara el camino para persistencia real.

**Mínimo para health check:**

- Perfil `aws` configura `DataSource` → Actuator reporta `db: UP`.

**Evolución:**

- Tabla `agent_traces` + JPA
- Reemplazar `InMemoryAgentTraceRepository` por implementación JDBC/JPA

---

## 9. Costos a controlar

| Recurso | Riesgo de costo | Control |
|---|---|---|
| **ECS Fargate** | Tareas 24/7 | Auto-scaling, apagar en dev, right-sizing CPU/mem |
| **ALB** | Costo fijo + LCU | Un ALB por entorno, no uno por microservicio en dev |
| **OpenAI API** | Tokens por request | `MERCHANT_AI_ENABLED`, rate limits, caching intents |
| **CloudWatch Logs** | Retención infinita | Retención 7–30 días, filtros |
| **RDS** | Instancia siempre encendida | `db.t4g.micro` en dev, apagar fuera de horario |
| **NAT Gateway** | Muy caro en VPC | Evitar NAT si el agente no necesita salida privada compleja en dev |
| **Secrets Manager** | Por secreto/mes | Pocos secretos, rotación solo si aplica |

---

## 10. Qué dejaríamos fuera en producción real

| Fuera del MVP | Por qué |
|---|---|
| Terraform / CDK | Este lab es manual para aprender; IaC vendría después |
| Multi-AZ complejo | MVP en 1 AZ para costo/simplicidad |
| WAF + Shield | Añadir cuando haya tráfico público real |
| CI/CD pipeline | GitHub Actions → ECR → ECS sería el siguiente paso |
| Vector DB (pgvector) | Etapa posterior de RAG avanzado |
| mTLS entre servicios | Cuando haya tools reales en otras cuentas VPC |
| Blue/green deploy | Cuando el servicio sea crítico |
| Lambda para el agente | Este diseño es **long-running HTTP** (ECS), no función por request |

---

## Perfil Spring `aws`

Archivo: `src/main/resources/application-aws.yml`

- Activa con `SPRING_PROFILES_ACTIVE=aws`
- Configura PostgreSQL por env vars
- Habilita health probes para ECS/Kubernetes
- Logs JSON para CloudWatch
- Ruta RAG configurable (`MERCHANT_RAG_DOCS_PATH`)

---

## Troubleshooting

| Problema | Causa probable | Solución |
|---|---|---|
| Contenedor no arranca | Falta `DATABASE_URL` | Verificar env vars / Secrets Manager |
| `db: DOWN` en health | RDS SG bloquea ECS | Abrir SG RDS al SG del servicio ECS |
| 502 en ALB | Health check falla | Revisar `/actuator/health`, `startPeriod` |
| RAG sin resultados | Docs no en `/app/docs` | Verificar COPY en Dockerfile o sync S3 |
| LLM no clasifica | `OPENAI_API_KEY` vacía | Secret + `MERCHANT_AI_ENABLED=true` |
