# ETAPA 12 — EKS (Kubernetes en AWS)

Misma aplicacion y misma imagen Docker de ECR, pero el orquestador pasa de **ECS Fargate** a **Amazon EKS** (Kubernetes gestionado).

## Objetivo

Entender **Kubernetes en AWS** desplegando el agente Merchant que ya funciona en Etapa 11, reutilizando RDS, S3, Secrets Manager, Bedrock y Lambda RAG.

Al terminar debes poder explicar en entrevista:

- Diferencia practica entre ECS y EKS
- Que es un Pod, Deployment, Service e Ingress
- Como un ALB llega a pods en EKS
- Como inyectar secretos y variables en workloads K8s

## Que aprendes

| Concepto K8s / AWS | Rol en esta etapa | Equivalente Etapa 11 (ECS) |
|--------------------|-------------------|----------------------------|
| **EKS Cluster** | Plano de control Kubernetes gestionado | ECS Cluster `merchant-agent-dev` |
| **Node group** | VMs donde corren los pods (EC2) | Fargate (sin nodos visibles) |
| **Pod** | Unidad minima: 1 contenedor `merchant-agent` | ECS Task |
| **Deployment** | Replica el pod, rolling update | ECS Service `desired-count: 1` |
| **Service (ClusterIP)** | Red interna estable hacia pods | Target group interno |
| **Ingress + ALB Controller** | Expone HTTP/80 al mundo | ALB + listener existente |
| **ConfigMap** | Config no sensible (region, paths RAG) | Env vars en task definition |
| **Secret / External Secrets** | Credenciales DB, tokens | Secrets Manager via ECS secrets |
| **Namespace** | Aislamiento logico `merchant-dev` | Convencion de nombres en ECS |
| **kubectl** | Operar el cluster desde CLI | `aws ecs update-service` |
| **IRSA** | IAM Role for Service Account (S3, Bedrock) | ECS Task Role |

## Arquitectura

### Antes (Etapa 11)

```
Postman / Lambda
        |
        v
ALB (merchant-agent-dev-alb)
        |
        v
ECS Fargate (task definition :4)
        |
        +-- RDS PostgreSQL
        +-- S3 (RAG)
        +-- Bedrock
        +-- Secrets Manager
```

### Despues (Etapa 12)

```
Postman / Lambda
        |
        v
ALB (Ingress — mismo DNS o nuevo)
        |
        v
EKS — namespace merchant-dev
  Deployment merchant-agent (replicas: 1)
  Pod(s) — imagen ECR :dev
        |
        +-- RDS PostgreSQL (reutilizado)
        +-- S3 (RAG)
        +-- Bedrock
        +-- Secrets Manager
        +-- Lambda RAG sync (sin cambios)
```

**Decision de diseno:** en dev coexisten ECS y EKS un tiempo corto. El teardown de Etapa 12 apaga EKS; ECS se puede dejar o apagar con `teardown-dev.cmd` completo.

## Alcance de implementacion

### Codigo Java

**Sin cambios funcionales.** La app ya soporta perfil `aws` (RDS, health probes, logs JSON). Solo se ajusta el empaquetado de despliegue.

### Archivos implementados

```
infra/
  env/dev.cmd                    # variables EKS_CLUSTER_NAME, etc.
  eks/
    cluster.yaml                 # plantilla eksctl
    namespace.yaml
    serviceaccount.yaml          # IRSA
    configmap.yaml
    deployment.yaml
    service.yaml
    ingress.yaml

scripts/
  setup-eks.ps1
  render-eks-manifests.ps1
  sync-k8s-secret.ps1
  deploy-eks-dev.cmd
  teardown-eks-dev.cmd
```

### Reutilizado sin cambios

| Recurso | Nombre |
|---------|--------|
| ECR | `merchant-agent-service:dev` |
| RDS | `merchant-agent-dev-db` |
| Secreto | `merchant-agent-dev/app-config` |
| S3 | `merchant-corp-rag-docs-dev-ACCOUNT` |
| Lambda | `merchant-agent-dev-rag-sync` |
| IAM execution patterns | Adaptados a IRSA (nuevo role `merchant-agent-dev-eks-pod-role`) |

## Desplegar

### Prerrequisitos locales

- [kubectl](https://kubernetes.io/docs/tasks/tools/)
- [eksctl](https://eksctl.io/installation/)
- Docker Desktop + AWS CLI perfil `merchant`
- Etapa 11 con RDS + Secrets Manager (recomendado)

```powershell
cd scripts
.\deploy-eks-dev.cmd
```

Pasos del script (8):

1. ECR repository
2. Build imagen Docker
3. Push a ECR
4. `setup-eks.ps1` — cluster + node group + OIDC + IRSA + ALB Controller (~15-20 min primera vez)
5. `sync-k8s-secret.ps1` — K8s Secret desde Secrets Manager
6. `render-eks-manifests.ps1` + `kubectl apply`
7. `kubectl rollout status`
8. DNS del Ingress → actualiza `AGENT_BASE_URL` para Lambda RAG

### Apagar

```cmd
:: Todo el lab (EKS + ECS + RDS + Lambda + S3 + IAM + ECR) — sin interacción
teardown-all-dev.cmd

:: Solo EKS (no borra RDS/ECS/Lambda)
teardown-eks-dev.cmd
```

Hallazgos y errores resueltos: [docs/APRENDIZAJES_Y_HALAZGOS.md](docs/APRENDIZAJES_Y_HALAZGOS.md) (secciones 14–15).

## Probar en Postman

Usa el DNS del **Ingress** (o el ALB que cree el controller):

```
GET  http://EKS_ALB_DNS/actuator/health
POST http://EKS_ALB_DNS/chat
GET  http://EKS_ALB_DNS/agent-traces/{conversationId}
```

Body chat (igual que antes):

```json
{
  "merchantId": "merchant-001",
  "message": "¿Cuál es la comisión por venta?"
}
```

### Prueba clave: mismo comportamiento que ECS

| Prueba | Esperado |
|--------|----------|
| Health | `"status": "UP"` |
| Chat | `conversationId` en respuesta |
| Traces | Traza en RDS (persiste tras redeploy) |
| RAG | Pregunta sobre comisiones usa docs de S3 |
| Lambda | Subir `.md` a S3 dispara reload (AGENT_BASE_URL actualizado) |

### Prueba exclusiva de Kubernetes

```powershell
# Ver pods
kubectl get pods -n merchant-dev

# Ver logs en vivo
kubectl logs -f deployment/merchant-agent -n merchant-dev

# Rolling restart (equivalente a force-new-deployment ECS)
kubectl rollout restart deployment/merchant-agent -n merchant-dev
kubectl rollout status deployment/merchant-agent -n merchant-dev
```

Despues del restart, `GET /agent-traces/{id}` debe seguir devolviendo la misma traza (RDS).

## Consola AWS — que revisar

| Servicio | Donde mirar |
|----------|-------------|
| **EKS** | Clusters → `merchant-agent-dev-eks` → Compute / Resources |
| **EC2** | Instances del node group (estado `running`) |
| **EC2 → LB** | ALB creado por Ingress Controller |
| **IAM** | Role IRSA del ServiceAccount |
| **CloudWatch** | Log group del cluster (opcional) + logs via `kubectl` |
| **RDS / S3 / Lambda** | Igual que Etapa 11 — deben seguir funcionando |

Comparacion mental obligatoria:

```
ECS Console          →  kubectl get all -n merchant-dev
Task definition      →  Deployment YAML
Service + TG           →  Service + Ingress
Task events            →  kubectl describe pod
```

## ECS vs EKS — respuesta de entrevista

| Criterio | ECS Fargate | EKS |
|----------|-------------|-----|
| Complejidad | Baja | Media-alta |
| Portabilidad | AWS-only | Kubernetes estandar |
| Escalado | Service auto-scaling | HPA, cluster autoscaler |
| Networking | ALB + target group directo | Service + Ingress + controller |
| Coste dev | Menor | Control plane ~$73/mes + nodos |
| Cuando elegir | Pocos servicios, equipo pequeno | Ecosistema K8s, multi-cloud, muchos microservicios |

**Misma imagen Docker.** Solo cambia quien la orquesta.

## Recursos DEV (nombres propuestos)

| Recurso | Nombre |
|---------|--------|
| EKS cluster | `merchant-agent-dev-eks` |
| Node group | `merchant-agent-dev-ng` |
| Namespace | `merchant-dev` |
| Deployment | `merchant-agent` |
| Ingress | `merchant-agent-ingress` |
| Pod IAM role | `merchant-agent-dev-eks-pod-role` |

## Costes estimados (dev)

| Recurso | ~Coste/mes |
|---------|------------|
| EKS control plane | ~$73 |
| 1 nodo EC2 `t3.small` | ~$15 |
| ALB (si no reutilizas el de ECS) | ~$16 |
| RDS + S3 + Lambda | ya desplegados en Etapas 10-11 |

**Total incremental Etapa 12:** ~$88-104/mes si mantienes ECS + EKS + ALB + RDS.

Recomendacion: al terminar de practicar, ejecutar `teardown-all-dev.cmd` (un solo comando, sin confirmacion).

## Prerrequisitos

- Etapa 11 desplegada y probada (o al menos RDS + secretos + ECR con imagen actual)
- Herramientas locales:
  - `kubectl` — [instalar](https://kubernetes.io/docs/tasks/tools/)
  - `eksctl` (recomendado) o AWS CLI para crear cluster
- Docker Desktop corriendo
- Perfil AWS `merchant` configurado

## Riesgos y decisiones

| Tema | Decision |
|------|----------|
| Fargate vs EC2 nodes | EC2 node group en dev (mas barato que Fargate profiles para 1 pod) |
| Secretos | External Secrets Operator **o** script que genera K8s Secret desde Secrets Manager en deploy |
| ALB duplicado | Ingress crea/usar ALB; actualizar `AGENT_BASE_URL` para Lambda |
| Coexistencia ECS+EKS | Aceptable en dev; no en prod sin motivo |

## Criterios de aceptacion

- [ ] Cluster EKS activo con al menos 1 pod `Running`
- [ ] Ingress con DNS publico responde `GET /actuator/health` → UP
- [ ] `POST /chat` devuelve respuesta con `conversationId`
- [ ] `GET /agent-traces/{id}` lee traza desde RDS
- [ ] `kubectl rollout restart` no borra trazas historicas
- [ ] Lambda RAG sigue funcionando tras actualizar `AGENT_BASE_URL`
- [ ] `teardown-all-dev.cmd` apaga EKS + ECS/RDS sin interaccion

## Siguiente etapa

**Etapa 13:** AgentCore + MCP — el agente invoca herramientas externas (no solo RAG + keywords).

## Documentos relacionados

- [README_ETAPA11.md](README_ETAPA11.md) — ALB + RDS (base de esta etapa)
- [README_AWS.md](README_AWS.md) — Arquitectura completa
- [docs/APRENDIZAJES_Y_HALAZGOS.md](docs/APRENDIZAJES_Y_HALAZGOS.md) — Errores y aprendizajes
