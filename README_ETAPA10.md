# ETAPA 10 — Lambda + S3 Events (RAG event-driven)

Recarga automatica del conocimiento RAG cuando se sube o actualiza un `.md` en S3.

## Que aprendes

| Servicio | Rol en esta etapa |
|----------|-------------------|
| **S3 Event Notifications** | Dispara Lambda al crear objetos `docs/*.md` |
| **AWS Lambda** | Orquesta la recarga llamando al agente |
| **Secrets Manager** | Token interno + URL del agente (`AGENT_BASE_URL`) |
| **ECS** | Expone `POST /internal/rag/reload` protegido por token |

## Arquitectura

```
docs/*.md subido a S3
        |
        v
S3 Event (ObjectCreated)
        |
        v
Lambda merchant-agent-dev-rag-sync
        |
        v
POST /internal/rag/reload  (X-Internal-Token)
        |
        v
S3 sync + re-ingesta en memoria (sin redeploy ECS)
```

## Desplegar

```powershell
cd scripts
.\deploy-dev.cmd
```

El script:
1. Crea el secreto con `MERCHANT_INTERNAL_TOKEN` y `AGENT_BASE_URL`
2. Despliega la Lambda Python
3. Configura la notificacion S3 -> Lambda

## Probar en Postman

### 1. Health

`GET http://IP:8080/actuator/health`

### 2. Reload manual (opcional)

`POST http://IP:8080/internal/rag/reload`

Header: `X-Internal-Token: merchant-dev-internal-TU_ACCOUNT_ID`

Respuesta esperada:
```json
{
  "filesDownloaded": 5,
  "documentsLoaded": 5,
  "chunksLoaded": 20
}
```

### 3. Prueba event-driven (la importante)

**Paso A** — Sube un doc nuevo a S3:

```powershell
aws s3 cp docs/comisiones.md s3://merchant-corp-rag-docs-dev-ACCOUNT/docs/ --profile merchant --region us-east-1
```

**Paso B** — Espera 10-30 segundos (Lambda + reload).

**Paso C** — Postman:

```json
POST http://IP:8080/chat
{
  "merchantId": "merchant-001",
  "message": "¿Cuál es la política de comisiones?"
}
```

Esperado: `intent: KNOWLEDGE_QUERY`, `source: RAG`, respuesta mencionando tarifas (1.8%, 2.5%, etc.).

### 4. Ver logs Lambda

```powershell
aws logs tail /aws/lambda/merchant-agent-dev-rag-sync --follow --profile merchant --region us-east-1
```

## Archivos clave

| Archivo | Proposito |
|---------|-----------|
| `src/.../RagReloadController.java` | Endpoint interno |
| `infra/lambda/rag-doc-changed/handler.py` | Lambda handler |
| `docs/comisiones.md` | Documento de prueba |
| `infra/env/dev.cmd` | Nombres Lambda |

## Apagar

```powershell
.\teardown-dev.cmd
```

Elimina Lambda, notificacion S3, ECS, bucket, secreto.

## Siguiente etapa

**Etapa 11:** ALB + RDS (ver [README_ETAPA11.md](README_ETAPA11.md)).
