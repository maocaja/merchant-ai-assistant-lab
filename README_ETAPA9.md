# ETAPA 9 — Secrets Manager + Amazon Bedrock

Clasificación de intención con **LLM real** en AWS, sin secretos en código ni en la task definition en texto plano.

## Qué aprendes

| Servicio | Rol en esta etapa |
|----------|-------------------|
| **Secrets Manager** | `MERCHANT_AI_ENABLED` y `BEDROCK_MODEL_ID` inyectados en el contenedor |
| **Bedrock** | Modelo `amazon.nova-lite-v1:0` vía IAM (task role) |
| **IAM** | Execution role lee secretos; task role invoca Bedrock |
| **ECS** | Bloque `secrets` en la task definition |

## Antes de desplegar

1. **Habilitar modelo en Bedrock** (consola → us-east-1 → Amazon Bedrock → Model access):
   - `Amazon Nova Lite` (`amazon.nova-lite-v1:0`)
2. Perfil AWS `merchant` configurado (`scripts\setup-aws-profile.cmd`)
3. Docker Desktop en marcha

## Desplegar

```powershell
cd scripts
.\deploy-dev.cmd
```

El script crea/actualiza el secreto `merchant-agent-dev/app-config` con:

```json
{
  "MERCHANT_AI_ENABLED": "true",
  "BEDROCK_MODEL_ID": "amazon.nova-lite-v1:0"
}
```

## Probar con Postman

**Health:** `GET http://IP:8080/actuator/health`

**Chat con LLM** (mensaje sin keywords exactas):

```json
POST http://IP:8080/chat
{
  "merchantId": "merchant-001",
  "message": "¿Cuánto facturé hoy?"
}
```

Esperado: `intent: SALES_QUERY`, respuesta con ventas. En logs CloudWatch: `agent_chat_completed` con clasificación vía LLM.

**RAG** (sigue funcionando):

```json
{
  "merchantId": "merchant-001",
  "message": "¿Cuál es la política de devolución?"
}
```

## Arquitectura

```
Postman → ECS Fargate
              │
              ├── Secrets Manager (MERCHANT_AI_ENABLED, BEDROCK_MODEL_ID)
              ├── Bedrock Converse (IAM task role)
              ├── S3 (docs RAG)
              └── Fallback keyword router si AI deshabilitada o falla
```

## Cambios en código

- `spring-ai-starter-model-bedrock-converse` en `pom.xml`
- Perfil Spring `bedrock` → `application-bedrock.yml`
- `MerchantAiAvailability` usa `ChatModel` (Bedrock u OpenAI), no solo API key OpenAI

## Apagar

```powershell
.\teardown-dev.cmd
```

Borra el secreto, ECS, S3, etc. Los roles IAM se conservan (sin coste).

## Siguiente etapa

**Etapa 10:** Lambda + S3 events (ver [README_ETAPA10.md](README_ETAPA10.md)).
