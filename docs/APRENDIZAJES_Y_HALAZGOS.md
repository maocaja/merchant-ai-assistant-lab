# Aprendizajes y hallazgos — Merchant Corp / AWS

Documento de estudio con todo lo vivido en el lab: conceptos, errores reales, cómo los resolvimos y qué debes recordar para entrevistas.

**Última actualización:** Etapa 12 (EKS) + teardown completo sin interacción

---

## Índice

1. [Mapa mental: qué hicimos](#1-mapa-mental-qué-hicimos)
2. [Conceptos AWS que debes dominar](#2-conceptos-aws-que-debes-dominar)
3. [Flujo de despliegue (lab vs empresa)](#3-flujo-de-despliegue-lab-vs-empresa)
4. [Errores reales y cómo los resolvimos](#4-errores-reales-y-cómo-los-resolvimos)
5. [Hallazgos de configuración Spring Boot](#5-hallazgos-de-configuración-spring-boot)
6. [IAM: lo que confunde a todos](#6-iam-lo-que-confunde-a-todos)
7. [Consola AWS: dónde mirar](#7-consola-aws-dónde-mirar)
8. [Docker en Windows](#8-docker-en-windows)
9. [Estructura empresarial del repo](#9-estructura-empresarial-del-repo)
10. [Etapa 8 — S3 + RAG en cloud](#10-etapa-8--s3--rag-en-cloud)
11. [Etapa 9 — Secrets Manager + Bedrock](#11-etapa-9--secrets-manager--bedrock)
12. [Etapa 10 — Lambda + S3 events](#12-etapa-10--lambda--s3-events)
13. [Etapa 11 — ALB + RDS](#13-etapa-11--alb--rds)
14. [Etapa 12 — EKS + Kubernetes](#14-etapa-12--eks--kubernetes)
15. [Teardown: apagar todo sin sorpresas](#15-teardown-apagar-todo-sin-sorpresas)
16. [Costes y buenas prácticas](#16-costes-y-buenas-prácticas)
17. [Preguntas de entrevista con respuestas cortas](#17-preguntas-de-entrevista-con-respuestas-cortas)
18. [Checklist antes de un deploy](#18-checklist-antes-de-un-deploy)
19. [Próximas etapas](#19-próximas-etapas)

---

## 1. Mapa mental: qué hicimos

```
Código Java (Spring Boot)
        │
        ▼
   Dockerfile ──► docker build (tu PC)
        │
        ▼
   Imagen Docker (JAR + Java + docs embebidos)
        │
        ▼
   ECR (almacén de imágenes en AWS)
        │
        ▼
   ECS Task Definition (receta: CPU, RAM, env vars, roles)
        │
        ▼
   ECS Fargate Service (corre el contenedor 24/7 en DEV)
        │
        ├──► CloudWatch Logs (stdout JSON)
        ├──► S3 (documentos RAG externos)
        └──► IP pública :8080 (sin ALB en DEV)
```

**No usamos docker-compose en AWS.** Compose es solo para local. En la nube: ECR + ECS.

---

## 2. Conceptos AWS que debes dominar

### IAM
- **Usuario IAM:** identidad con permisos. Puede tener acceso a consola y/o CLI.
- **Access Key ID + Secret Access Key:** solo para CLI/SDK. **No** es el nombre de usuario ni la contraseña de consola.
- **Rol IAM:** identidad temporal que asume un servicio (ECS, Lambda). No tiene contraseña.

### ECR (Elastic Container Registry)
- GitHub de imágenes Docker, pero privado en tu cuenta AWS.
- Formato: `ACCOUNT.dkr.ecr.REGION.amazonaws.com/REPO:TAG`

### ECS Fargate
- Ejecuta contenedores **sin administrar servidores**.
- Tú defines imagen, CPU, RAM; AWS pone la máquina invisible.

### Task Definition
- JSON con la "receta" del contenedor: imagen, puertos, variables de entorno, health check, logs.
- Cada cambio genera una **nueva revisión** (`merchant-agent-dev:1`, `:2`, …).

### Execution role vs Task role (muy preguntado)

| Rol | Quién lo usa | Para qué |
|-----|--------------|----------|
| **Execution role** | Plataforma ECS | Descargar imagen de ECR, escribir logs en CloudWatch |
| **Task role** | Tu aplicación dentro del contenedor | Leer S3, llamar a Bedrock, DynamoDB, etc. |

**Regla:** la app nunca usa tus credenciales personales en producción; usa el task role.

### S3
- Almacén de objetos (archivos). Bucket → carpetas (prefix) → objetos.
- Ideal para docs RAG, artefactos, backups. Barato y durable.

### CloudWatch Logs
- Centraliza logs. Cada línea de `stdout` del contenedor va aquí en JSON.

### Región
- Los recursos viven en **una región**. Si despliegas en `us-east-1` y miras `us-east-2`, no verás nada.

---

## 3. Flujo de despliegue (lab vs empresa)

| Paso | Lab (hoy) | Empresa real |
|------|-----------|--------------|
| Build | `docker build` en tu PC | GitHub Actions / CodeBuild |
| Push imagen | `docker push` manual | Automático en pipeline |
| Crear S3, ECS, IAM | `deploy-dev.cmd` | Terraform / CDK (una vez) |
| Nueva versión | Ejecutar script o redeploy | `git push` → pipeline |
| Apagar | `teardown-all-dev.cmd` (sin interacción) | Solo en DEV; prod no se borra |

**Lo que aprendes con el script manual es el mismo flujo que automatiza CI/CD.**

---

## 4. Errores reales y cómo los resolvimos

### 4.1 "No veo nada en la consola AWS"

| Causa | Solución |
|-------|----------|
| Región incorrecta (`us-east-2` vs `us-east-1`) | Cambiar a **N. Virginia (us-east-1)** |
| Mirar widget "Applications" en la home | Ir a **ECS**, **S3**, **CloudWatch** directamente |
| Cuenta AWS distinta | Verificar Account ID arriba a la derecha |

**Aprendizaje:** la home de AWS no lista tus despliegues. Hay que entrar al servicio concreto.

---

### 4.2 PowerShell bloquea scripts (`.ps1`)

```
la ejecución de scripts está deshabilitada en este sistema
```

**Solución:** usar `.cmd` que llama PowerShell con `-ExecutionPolicy Bypass`, o ejecutar `setup-aws-profile.cmd` / `deploy-dev.cmd` (no `.ps1` directo).

**Aprendizaje:** en empresas con políticas corporativas, los `.cmd` o CI/CD evitan este problema.

---

### 4.3 AWS CLI "no encontrado" dentro del script

El PATH de la terminal no incluía `C:\Program Files\Amazon\AWSCLIV2`.

**Solución:** los scripts añaden AWS CLI al PATH al inicio.

**Aprendizaje:** tras instalar herramientas, a veces hay que **cerrar y reabrir** la terminal.

---

### 4.4 Credenciales IAM mal copiadas

Error: `InvalidClientTokenId` — token de seguridad inválido.

| Error común | Detalle |
|-------------|---------|
| Pegar Secret Key en campo Access Key | Access Key = 20 chars, empieza con `AKIA` |
| Mezclar ambas keys al copiar | Descargar el `.csv` de IAM al crear la key |
| Usar contraseña de consola en CLI | No funciona; son sistemas distintos |

**Aprendizaje:** Access Key y Secret Key solo se ven **una vez** al crearlas. Si se pierden, hay que rotar (crear nueva, borrar vieja).

---

### 4.5 Docker "Engine starting" infinito

El motor llevaba horas colgado; `docker info` no respondía.

**Solución:**
```powershell
wsl --shutdown
# Reiniciar Docker Desktop
docker info
```

**Aprendizaje:** Docker en Windows depende de **WSL2**. Si WSL se corrompe, Docker no arranca.

---

### 4.6 Deploy interrumpido (^C)

El script se canceló tras crear ECR. Quedaron recursos a medias (cluster sin servicio, etc.).

**Solución:** volver a ejecutar `deploy-dev.cmd` o completar pasos manualmente (SG + ECS service).

**Aprendizaje:** los scripts de deploy deben ser **idempotentes** (poder re-ejecutarlos sin romper). El nuestro lo es en gran parte.

---

### 4.7 Task definition: variables de entorno corruptas

**El bug más importante de la Etapa 8.**

Al reemplazar placeholders en el JSON:
- `S3_BUCKET` reemplazó también dentro de `MERCHANT_RAG_S3_BUCKET`
- `REGION` reemplazó dentro de `AWS_REGION`

Resultado en ECS:
```
MERCHANT_RAG_merchant-corp-rag-docs-dev-...  ❌  (debería ser MERCHANT_RAG_S3_BUCKET)
AWS_us-east-1                                 ❌  (debería ser AWS_REGION)
```

**Solución:** placeholders únicos con delimitadores:
```
__S3_BUCKET__  __REGION__  __IMAGE_URI__
```

**Aprendizaje:** en plantillas (JSON, Terraform, YAML), usa tokens que **no puedan aparecer como substring** de otras claves. Error clásico de find-and-replace.

---

### 4.8 App no arranca en ECS (Spring Boot)

Errores en logs CloudWatch:

```
management.endpoints.access.default y management.endpoints.enabled-by-default
son mutuamente excluyentes
```

**Causa:** Spring Boot 3.4 cambió propiedades de Actuator; no se pueden usar ambas a la vez.

**Solución:** quitar `enabled-by-default` de `application.yml`.

Segundo error:
```
OpenAI API key must be set
```

**Causa:** Spring AI intenta crear beans aunque `MERCHANT_AI_ENABLED=false`.

**Solución:** default `spring.ai.openai.api-key: lab-disabled` para que arranque sin key real.

**Aprendizaje:** siempre revisar **CloudWatch Logs** cuando ECS reinicia tareas en bucle. El "Stopped reason" suele ser `Essential container exited`.

---

### 4.9 Chat responde UNSUPPORTED

**Causa:** el `IntentRouter` usa keywords con **tilde**: `devolución`, `política`, `datáfono`.

Mensaje `"politica de devolucion"` (sin tilde) → no coincide → `UNSUPPORTED`.

**Solución para probar:** usar `"politica y devolución"` o `"datáfono"`.

**Aprendizaje:** routing por keywords es frágil; por eso en etapas posteriores se usa LLM (Bedrock) para clasificar intención.

---

### 4.10 PowerShell: `$Args` reservado en `setup-alb-rds.ps1` (Etapa 11)

El parámetro del helper `Invoke-Aws` se llamaba `$Args`, que en PowerShell es la variable automática de argumentos del script. Con `$ErrorActionPreference = "Stop"`, los comandos `aws` fallaban de forma silenciosa o confusa.

**Solución:** renombrar a `$AwsArgs` y usar helpers `Test-AwsExists`, `Get-AwsTextOrNull`, `Invoke-AwsQuiet`.

**Aprendizaje:** nunca uses `$Args` como nombre de parámetro en funciones PowerShell.

---

### 4.11 Secreto JSON inválido en Secrets Manager (Etapa 11)

PowerShell guardaba el JSON como `{MERCHANT_AI_ENABLED:true}` **sin comillas** en las claves/valores string. ECS no podía parsear el secreto al arrancar.

**Solución:** escribir JSON a archivo temporal con `UTF8Encoding($false)` (sin BOM) y usar `file://` en `aws secretsmanager put-secret-value`.

**Aprendizaje:** nunca construyas JSON con interpolación de strings en PowerShell/cmd; siempre serializa con `ConvertTo-Json` o escribe a archivo.

---

### 4.12 `FileAlreadyExistsException` al sincronizar RAG desde S3 (Etapa 11)

Al reiniciar el pod/contenedor, `S3RagDocumentSyncService` intentaba descargar `.md` a `/app/docs/*.md` sin borrar el archivo previo (la imagen Docker ya embebe docs).

**Solución:** en `S3RagDocumentSyncService.java`, borrar el archivo local antes de `downloadFile` desde S3.

**Aprendizaje:** sync idempotente = sobrescribir o borrar-antes-de-escribir, no asumir directorio vacío.

---

### 4.13 EKS: versión Kubernetes no soportada (Etapa 12)

`cluster.yaml` tenía `version: "1.29"` pero EKS ya no la soportaba en `us-east-1`.

**Solución:** actualizar a `1.32` (versión soportada al desplegar).

**Aprendizaje:** comprobar versiones soportadas con `aws eks describe-addon-versions` o la consola antes de fijar la versión en `eksctl`.

---

### 4.14 EKS en VPC distinta a RDS/ECS (Etapa 12)

El primer cluster EKS se creó en otra VPC (`vpc-080c45c6...`) mientras RDS y ECS usaban la VPC compartida (`vpc-0c6a8e5f477b5aea4`). Resultado: timeout de conexión a RDS.

**Solución:** recrear cluster en la **misma VPC** que ECS/RDS (`infra/eks/cluster.yaml` + `setup-eks.ps1` usan la default VPC donde vive RDS).

**Aprendizaje:** EKS, RDS y ALB deben compartir VPC (o tener peering/rutas); si no, los security groups no bastan.

---

### 4.15 Script EKS interrumpido → cluster sin node group (Etapa 12)

`deploy-eks-dev.cmd` se cortó (~15–20 min de espera). Quedó el control plane ACTIVE pero sin node group → ningún pod podía programarse.

**Solución:**
- `setup-eks.ps1` ahora detecta cluster sin node group y ejecuta `eksctl create nodegroup`
- Si el cluster se acaba de crear, espera a que el node group aparezca antes de intentar crearlo de nuevo

**Aprendizaje:** crear cluster EKS tarda mucho; la terminal puede cortar pero AWS sigue trabajando. Verificar con `aws eks describe-nodegroup` antes de asumir fallo.

---

### 4.16 Secret K8s con comillas literales (Etapa 12)

`sync-k8s-secret.ps1` generaba `MERCHANT_AI_ENABLED="true"` (con comillas en el valor). Spring leía `"true"` en lugar de `true` → AI deshabilitada o comportamiento errático.

**Solución:** escribir env file sin comillas extra alrededor de valores simples.

**Aprendizaje:** validar el Secret con `kubectl get secret -o yaml` y decodificar un valor antes de debuggear la app.

---

### 4.17 IRSA con OIDC viejo tras recrear cluster (Etapa 12)

Al recrear EKS, el OIDC provider cambió (`3BF95F96...` → `BEC63F17...`) pero los roles IAM (`merchant-agent-dev-eks-pod-role`, `merchant-agent-dev-alb-controller-role`) seguían con trust policy apuntando al OIDC **anterior**.

| Síntoma | Rol afectado |
|---------|--------------|
| S3 403 en pod | `merchant-agent-dev-eks-pod-role` |
| Ingress sin ADDRESS, logs `ec2:DescribeRouteTables` 403 | `merchant-agent-dev-alb-controller-role` |

**Solución:** `setup-eks.ps1` ahora sincroniza automáticamente el `assume-role-policy` con el OIDC actual y reinicia el ALB controller.

**Aprendizaje:** IRSA = trust policy del rol IAM debe coincidir **exactamente** con el issuer OIDC del cluster actual. Recrear cluster ⇒ actualizar trust.

---

### 4.18 Ingress sin ADDRESS — ALB en `provisioning` (Etapa 12)

El Ingress mostraba DNS enseguida pero `Invoke-RestMethod` fallaba con "no se puede resolver el nombre remoto". El ALB seguía en estado `provisioning` 2–3 minutos.

**Solución:**
- Anotación `alb.ingress.kubernetes.io/subnets` en `ingress.yaml` (subnets públicas de la VPC)
- `deploy-eks-dev.cmd` espera hasta que `/actuator/health` responda `UP`, no solo DNS del Ingress

**Aprendizaje:** DNS del Ingress ≠ ALB listo. Verificar con `aws elbv2 describe-load-balancers` → `State.Code = active`.

---

### 4.19 `AGENT_BASE_URL` y endpoint de traces (Etapa 12)

- Tras migrar a EKS, Lambda RAG necesita la URL del **nuevo** ALB del Ingress
- El endpoint de traces es `GET /agent-traces/{conversationId}`, no `/api/agent-traces`

**Solución:** `deploy-eks-dev.cmd` paso 8 actualiza `AGENT_BASE_URL` en Secrets Manager con el DNS del Ingress EKS.

---

### 4.20 Teardown: roles IAM y ECR no se borraban (post-lab)

`teardown-dev.cmd` original conservaba roles IAM "sin coste" y solo borraba el tag ECR `:dev`, dejando el repositorio con ~23 imágenes. Además tenía `pause` y `teardown-eks-dev.cmd` pedía confirmación `(s/N)`.

**Problemas adicionales encontrados:**

| Problema | Causa |
|----------|-------|
| Roles IAM no borrados | PowerShell recibía `role1,role2,role3` como un solo string |
| ALB EKS huérfano | `teardown-dev` no borraba ALBs creados por Ingress (`k8s-merchant-merchant-*`) |
| ECS cluster `INACTIVE` | Queda sin coste pero visible; `delete-cluster` a veces requiere reintento |

**Solución:** ver [sección 15 — Teardown](#15-teardown-apagar-todo-sin-sorpresas).

## 5. Hallazgos de configuración Spring Boot

| Tema | Qué aprendimos |
|------|----------------|
| Perfiles | `default` (local/lab), `aws` (con PostgreSQL) |
| Actuator | `/actuator/health` — ECS y ALB lo usan para health checks |
| Logs JSON | `logstash` format → CloudWatch Insights puede filtrar por `conversationId` |
| RAG al arranque | `@PostConstruct` en `RagConfiguration` → sync S3 + ingest |
| Variables env | `MERCHANT_RAG_S3_BUCKET` mapea a `merchant.rag.s3-bucket` en YAML |

---

## 6. IAM: lo que confunde a todos

| Concepto | Qué es | Para qué sirve |
|----------|--------|----------------|
| Usuario IAM | `mauricio-dev` | Consola web + opcionalmente CLI |
| Access Key | `AKIA...` | Solo CLI/SDK |
| Secret Key | ~40 caracteres | Solo CLI/SDK, con la Access Key |
| Perfil CLI | `merchant` en `~/.aws/credentials` | Identificar qué credenciales usa `aws` |
| Execution role | Rol de ECS | ECR + CloudWatch |
| Task role | Rol del contenedor | S3, Bedrock, etc. |

**En entrevista:** "La aplicación en ECS asume un task role con permisos mínimos para leer el bucket S3 de documentos RAG; las credenciales del desarrollador no van en el contenedor."

---

## 7. Consola AWS: dónde mirar

Siempre **us-east-1** para este proyecto.

| Quiero ver… | Servicio | Nombre del recurso |
|-------------|----------|-------------------|
| Contenedor corriendo | ECS → Clusters | `merchant-agent-dev` |
| Tareas fallidas | ECS → Cluster → Tasks (Stopped) | Ver "Stopped reason" |
| Imagen Docker | ECR | `merchant-agent-service:dev` |
| Documentos RAG | S3 | `merchant-corp-rag-docs-dev-ACCOUNT` |
| Logs de la app | CloudWatch → Log groups | `/ecs/merchant-agent-dev` |
| Permisos del contenedor | IAM → Roles | `merchant-agent-dev-task-role` |
| Cluster Kubernetes | EKS → Clusters | `merchant-agent-dev-eks` |
| Pods / Ingress | `kubectl` o EKS console | namespace `merchant-dev` |
| ALB EKS | EC2 → Load Balancers | `k8s-merchant-merchant-*` |

**Enlace directo ECS:**  
`https://us-east-1.console.aws.amazon.com/ecs/v2/clusters/merchant-agent-dev`

---

## 8. Docker en Windows

| Comando | Para qué |
|---------|----------|
| `docker info` | ¿Motor corriendo? |
| `docker build -t repo:tag .` | Construir imagen |
| `docker compose up` | **Solo local** (app + Postgres) |
| `docker push` | Subir a ECR |

**Dockerfile multi-stage:**
1. Stage 1: compila con Maven → JAR
2. Stage 2: solo JRE + JAR + docs → imagen pequeña

---

## 9. Estructura empresarial del repo

```
infra/env/dev.cmd          ← Single source of truth (nombres DEV)
infra/ecs/task-definition-dev.json
scripts/deploy-dev.cmd       ← Pipeline manual ECS (= CI/CD futuro)
scripts/deploy-eks-dev.cmd   ← Pipeline manual EKS (Etapa 12)
scripts/teardown-all-dev.cmd ← Apaga todo sin interacción
scripts/teardown-dev.cmd     ← ECS/RDS/Lambda/S3/IAM/ECR
scripts/teardown-eks-dev.cmd ← Solo EKS
scripts/teardown-cleanup.ps1 ← Helper IAM/ECR/ALB EKS
scripts/sync-rag-docs-dev.cmd
docs/runbooks/deploy-dev.md  ← Procedimiento operativo
```

### Por qué importa

- **Entornos separados:** `dev`, luego `staging`, `prod`
- **Nombres predecibles:** `{servicio}-{entorno}`
- **Runbook:** cualquier dev sabe desplegar y apagar
- **Scripts ≠ prod:** en empresa el pipeline ejecuta lo mismo sin intervención humana

### Nomenclatura DEV actual

| Recurso | Nombre |
|---------|--------|
| Cluster ECS | `merchant-agent-dev` |
| Servicio ECS | `merchant-agent` |
| Bucket S3 | `merchant-corp-rag-docs-dev-ACCOUNT` |
| Log group | `/ecs/merchant-agent-dev` |
| Imagen | `merchant-agent-service:dev` |
| Execution role | `merchant-agent-dev-execution-role` |
| Task role | `merchant-agent-dev-task-role` |

---

## 10. Etapa 8 — S3 + RAG en cloud

### Flujo

1. `deploy-dev.cmd` hace `aws s3 sync docs/` → bucket
2. ECS arranca contenedor con `MERCHANT_RAG_S3_BUCKET` configurado
3. `S3RagDocumentSyncService` descarga `.md` → `/app/docs`
4. `KnowledgeIngestionService` ingiere chunks para RAG
5. `/chat` con intent `KNOWLEDGE_QUERY` responde con contenido de los docs

### Actualizar docs sin rebuild

```powershell
.\sync-rag-docs-dev.cmd
aws ecs update-service --cluster merchant-agent-dev --service merchant-agent --force-new-deployment --profile merchant --region us-east-1
```

**Aprendizaje empresarial:** separar **código** (imagen Docker) de **datos** (S3). Cambias políticas de devolución sin pasar por CI/CD de la app.

---

## 11. Etapa 9 — Secrets Manager + Bedrock

### Flujo

1. `deploy-dev.cmd` crea el secreto `merchant-agent-dev/app-config` (JSON)
2. **Execution role** lee el secreto; ECS inyecta `MERCHANT_AI_ENABLED` y `BEDROCK_MODEL_ID` en el contenedor
3. **Task role** invoca Bedrock (`bedrock:InvokeModel`)
4. Perfil Spring `bedrock` activa `spring-ai-starter-model-bedrock-converse`
5. `LlmIntentClassifier` clasifica intención; si falla o AI deshabilitada → keyword router

### Execution role vs Task role (ampliado)

| Acción | Rol |
|--------|-----|
| Leer secreto para arrancar contenedor | Execution role |
| Invocar Bedrock en runtime | Task role |
| Leer S3 (docs RAG) | Task role |

### Antes del deploy

En consola Bedrock (us-east-1) → **Model access** → habilitar **Amazon Nova Lite**.

### Probar LLM en Postman

Mensaje sin keyword exacta: `"¿Cuánto facturé hoy?"` → `SALES_QUERY` vía Bedrock (no `UNSUPPORTED`).

---

## 12. Etapa 10 — Lambda + S3 events

### Flujo

1. Se sube/actualiza `docs/*.md` en S3
2. S3 notifica a Lambda `merchant-agent-dev-rag-sync`
3. Lambda lee `AGENT_BASE_URL` y `MERCHANT_INTERNAL_TOKEN` desde Secrets Manager
4. Lambda llama `POST /internal/rag/reload`
5. El agente re-sincroniza S3 y re-ingiere chunks **sin redeploy**

### Por qué Lambda y no otro redeploy ECS

- Redeploy: 2-3 minutos, reinicia todo el contenedor
- Reload en memoria: segundos, solo actualiza conocimiento

### Concepto entrevista

**Event-driven architecture:** el productor de datos (S3) notifica al consumidor (agente vía Lambda); no hay polling.

---

## 13. Etapa 11 — ALB + RDS

### Flujo

1. `deploy-dev.cmd` ejecuta `setup-alb-rds.ps1` → crea ALB, target group, RDS Postgres, security groups
2. ECS Fargate registra tasks en el target group (tipo `ip`)
3. La app usa perfil `aws` → HikariCP conecta a RDS
4. `AgentTraceService` persiste trazas en PostgreSQL (sobreviven reinicios)

### Arquitectura de red

```
Internet → ALB SG → ECS SG → RDS SG (puerto 5432)
```

Cada capa solo acepta tráfico del security group anterior.

### Hallazgos clave

| Tema | Detalle |
|------|---------|
| URL estable | Postman usa DNS del ALB, no IP efímera de Fargate |
| RDS lento | Primera creación ~5–10 min; el script espera `available` |
| Health check | ALB y ECS usan `/actuator/health` |
| Persistencia | `GET /agent-traces/{id}` lee de RDS tras `rollout restart` |
| Script ALB/RDS | `setup-alb-rds.ps1` — cuidado con `$Args` en PowerShell |

### Probar persistencia

1. `POST /chat` → guardar `conversationId`
2. `aws ecs update-service --force-new-deployment`
3. `GET /agent-traces/{conversationId}` → debe seguir existiendo

Ver [README_ETAPA11.md](../README_ETAPA11.md).

---

## 14. Etapa 12 — EKS + Kubernetes

### Equivalencias ECS → K8s

| ECS (Etapa 11) | Kubernetes (Etapa 12) |
|----------------|----------------------|
| ECS Cluster | EKS Cluster |
| Fargate Task | Pod |
| ECS Service | Deployment + Service (ClusterIP) |
| ALB + Target Group | Ingress + AWS Load Balancer Controller |
| Task Definition env vars | ConfigMap + Secret |
| ECS Task Role | IRSA (ServiceAccount + IAM Role) |
| `aws ecs update-service` | `kubectl rollout restart` |

### Flujo de deploy

```
deploy-eks-dev.cmd
  [1-3]  build + push ECR (igual que ECS)
  [4]    setup-eks.ps1 (cluster, OIDC, IRSA, ALB controller, RDS SG)
  [5]    render-eks-manifests.ps1 + kubectl apply
  [6]    sync-k8s-secret.ps1 (Secrets Manager → K8s Secret)
  [7]    rollout status
  [8]    esperar Ingress UP + actualizar AGENT_BASE_URL
```

### IRSA (IAM Roles for Service Accounts)

```
Pod → ServiceAccount (merchant-agent)
    → OIDC token del cluster EKS
    → STS AssumeRoleWithWebIdentity
    → merchant-agent-dev-eks-pod-role
    → S3 + Bedrock
```

Condición en trust policy:
```
"${oidc_host}:sub" = "system:serviceaccount:merchant-dev:merchant-agent"
```

### AWS Load Balancer Controller

- Instalado vía `eksctl` addon o Helm (fallback)
- Crea ALB automáticamente al aplicar `Ingress`
- Necesita rol IAM propio con permisos EC2/ELB
- Requiere anotación de subnets en VPC no-default o multi-AZ

### Tiempos reales de deploy (primera vez)

| Paso | Duración aproximada |
|------|---------------------|
| EKS control plane | 15–20 min |
| Node group | 3–5 min |
| ALB provisioning | 2–3 min tras Ingress |
| **Total primera vez** | **~25–30 min** |

**Parece "pegado" pero no lo está** — la terminal corta; AWS sigue en background.

### Coexistencia ECS + EKS en dev

Durante la transición conviven dos ALBs (~$32/mes extra). Al terminar de practicar: `teardown-all-dev.cmd`.

### Mejoras implementadas en scripts (post-deploy)

| Script | Mejora |
|--------|--------|
| `setup-eks.ps1` | Sync OIDC trust automático; node group recovery; detecta ALB controller vía Helm |
| `ingress.yaml` | `alb.ingress.kubernetes.io/subnets` por defecto |
| `render-eks-manifests.ps1` | Inyecta subnet IDs |
| `deploy-eks-dev.cmd` | Espera health `UP`, no solo DNS |

Ver [README_ETAPA12.md](../README_ETAPA12.md).

---

## 15. Teardown: apagar todo sin sorpresas

### Scripts (sin interacción)

| Script | Alcance | Duración |
|--------|---------|----------|
| `teardown-all-dev.cmd` | **Todo:** EKS + ECS + RDS + Lambda + S3 + IAM + ECR | EKS ~10 min + resto ~2 min |
| `teardown-eks-dev.cmd` | Solo cluster EKS + roles IAM EKS | ~10 min |
| `teardown-dev.cmd` | ECS, RDS, ALB, Lambda, S3, IAM, ECR | ~2 min |
| `teardown-cleanup.ps1` | Helper: borrar roles IAM, repo ECR, ALB Ingress | Segundos |

### Orden correcto

```
teardown-all-dev.cmd
  → teardown-eks-dev.cmd   (primero EKS: nodos EC2 + control plane ~$73/mes)
  → teardown-dev.cmd       (después ECS/RDS/ALB ~$30+/mes)
```

### Qué borra cada paso (teardown-dev)

| Paso | Recurso |
|------|---------|
| 1 | ECS service → desired 0 + delete |
| 2 | ALB ECS + target group |
| 3 | ALB EKS (Ingress `k8s-merchant-merchant-*`) |
| 4 | RDS + subnet group |
| 5 | Lambda + notificación S3 |
| 6 | ECS cluster |
| 7 | S3 bucket |
| 8 | ECR repository completo |
| 9 | CloudWatch log groups |
| 10 | Security groups |
| 11 | Secrets Manager |
| 12 | Roles IAM (execution, task, lambda) |
| 13 | Task definitions |
| 14 | Verificación automática |

### Uso

```cmd
cd scripts
teardown-all-dev.cmd
```

Sin `pause`, sin `(s/N)`, sin confirmación.

### Restos aceptables

| Recurso | Nota |
|---------|------|
| ECS cluster `INACTIVE` | Sin coste; AWS puede tardar en purgarlo |
| Roles IAM huérfanos | Sin coste; el script intenta borrarlos |

### Regla de oro

> Siempre `teardown-all-dev.cmd` al terminar de practicar. El coste del olvido: EKS (~$88/mes) + RDS (~$15/mes) + ALB (~$16/mes).

---

## 16. Costes y buenas prácticas

| Recurso | Riesgo | Control |
|---------|--------|---------|
| ECS Fargate | ~$0.04/hora (512 CPU) | `teardown-dev.cmd` |
| EKS control plane | ~$73/mes | `teardown-eks-dev.cmd` |
| EKS node (t3.small) | ~$15/mes | Borrado con cluster |
| S3 | Centavos con pocos archivos | Borrar bucket en teardown |
| ECR | Centavos por GB | Borrar repositorio en teardown |
| ALB | ~$16/mes **por cada ALB** | Teardown borra ALB ECS + EKS |
| RDS (db.t3.micro) | ~$15/mes | `teardown-dev.cmd` |
| Lambda | Solo invocaciones | Borrada en teardown |

**Coste incremental Etapa 12 (ECS + EKS + 2 ALB + RDS):** ~$120–150/mes si no apagas.

**Regla de oro del lab:** `teardown-all-dev.cmd` cuando termines.

---

## 17. Preguntas de entrevista con respuestas cortas

**1. ¿Cómo desplegarías un microservicio Spring Boot en AWS?**  
Contenedorizo con Docker, subo la imagen a ECR, defino una task definition en ECS Fargate con variables de entorno y health check en `/actuator/health`, y los logs van a CloudWatch. En producción añadiría ALB y Secrets Manager.

**2. ¿Diferencia entre ECS y EKS?**  
Ambos orquestan contenedores. ECS es más simple y nativo AWS. EKS es Kubernetes gestionado; más flexible pero más complejo. Misma imagen de ECR puede correr en ambos.

**3. ¿Para qué sirve S3 en un agente RAG?**  
Almacenar documentos de conocimiento fuera de la imagen Docker, permitiendo actualizarlos sin redeploy y compartirlos entre réplicas.

**4. ¿Execution role vs task role?**  
Execution: ECS descarga imagen y escribe logs. Task: la aplicación accede a servicios AWS (S3, Bedrock).

**5. ¿Cómo debuggear un contenedor que no arranca en ECS?**  
CloudWatch Logs → mensaje de error de Spring. ECS Tasks → "Stopped reason". Verificar env vars en task definition.

**6. ¿Cómo sería el flujo con git push?**  
Push → CI corre tests → build imagen → push ECR → `ecs update-service` con nueva task definition. Infra base creada con Terraform.

**7. ¿Por qué no docker-compose en AWS?**  
Compose es para desarrollo local. En AWS se usa el orquestador del proveedor (ECS/EKS) con task definitions o manifiestos K8s.

**8. ¿Qué es IRSA en EKS?**  
IAM Roles for Service Accounts: el pod usa un token OIDC del cluster para asumir un rol IAM sin credenciales estáticas. Equivalente al ECS Task Role.

**9. ¿Cómo expone tráfico HTTP un servicio en EKS?**  
Service tipo ClusterIP (red interna) + Ingress + AWS Load Balancer Controller crea un ALB que enruta al Service/Pods.

**10. ¿Por qué el Ingress tiene DNS pero la app no responde?**  
El ALB puede estar en `provisioning` 2–3 min. Verificar `aws elbv2 describe-load-balancers` → `active` antes de probar.

---

## 18. Checklist antes de un deploy

- [ ] Docker Desktop → `docker info` responde
- [ ] AWS CLI → `aws sts get-caller-identity --profile merchant`
- [ ] Región mental: **us-east-1**
- [ ] Ejecutar desde `scripts/`: `.\deploy-dev.cmd`
- [ ] Esperar 2–3 min tras "Esperando arranque"
- [ ] Probar health: `Invoke-RestMethod http://IP:8080/actuator/health`
- [ ] Probar chat con keyword con tilde: `devolución`, `política`
- [ ] Probar LLM Bedrock: `¿Cuánto facturé hoy?` (sin keyword exacta)
- [ ] Bedrock Model access habilitado en us-east-1
- [ ] Ver logs: `aws logs tail /ecs/merchant-agent-dev --follow --profile merchant --region us-east-1`
- [ ] Al terminar: `teardown-all-dev.cmd`

### Checklist EKS (Etapa 12)

- [ ] `kubectl`, `eksctl`, `helm` instalados
- [ ] `aws eks update-kubeconfig --name merchant-agent-dev-eks`
- [ ] Ejecutar `deploy-eks-dev.cmd` — **esperar 25–30 min** la primera vez
- [ ] `kubectl get pods -n merchant-dev` → `1/1 Running`
- [ ] `kubectl get ingress -n merchant-dev` → ADDRESS con DNS
- [ ] Health: `http://ALB_DNS/actuator/health` → UP (puede tardar 2–3 min tras DNS)
- [ ] Chat + traces vía URL del Ingress
- [ ] `AGENT_BASE_URL` en Secrets Manager apunta al ALB EKS (para Lambda)
- [ ] Al terminar: `teardown-all-dev.cmd`

---

## 19. Próximas etapas

| Etapa | Tema | Concepto clave |
|-------|------|----------------|
| 13 | AgentCore + MCP | Agente con herramientas externas |
| 14 | CI/CD | `git push` → deploy automático |

---

## Comandos de referencia rápida

```powershell
# Setup (una vez)
cd scripts
.\setup-aws-profile.cmd

# Deploy DEV (ECS)
.\deploy-dev.cmd

# Deploy DEV (EKS — Etapa 12)
.\deploy-eks-dev.cmd

# Probar
Invoke-RestMethod http://ALB_DNS/actuator/health

# Logs ECS
aws logs tail /ecs/merchant-agent-dev --follow --profile merchant --region us-east-1

# Logs EKS
kubectl logs -f deployment/merchant-agent -n merchant-dev

# Sync solo docs RAG
.\sync-rag-docs-dev.cmd

# Apagar TODO (sin interacción)
.\teardown-all-dev.cmd
```

---

## Documentos relacionados

- [README_ETAPA8.md](../README_ETAPA8.md) — Objetivos y guía de estudio Etapa 8
- [README_ETAPA9.md](../README_ETAPA9.md) — Secrets Manager + Bedrock
- [README_ETAPA10.md](../README_ETAPA10.md) — Lambda + S3 events
- [README_ETAPA11.md](../README_ETAPA11.md) — ALB + RDS
- [README_ETAPA12.md](../README_ETAPA12.md) — EKS + Kubernetes
- [README_AWS.md](../README_AWS.md) — Arquitectura AWS completa
- [docs/runbooks/deploy-dev.md](runbooks/deploy-dev.md) — Runbook operativo
- [scripts/README.md](../scripts/README.md) — Qué hace cada script (incl. teardown)
- [infra/README.md](../infra/README.md) — Infraestructura por entorno

---

*Documento actualizado tras Etapa 12 (EKS) y teardown completo sin interacción (junio 2026).*
