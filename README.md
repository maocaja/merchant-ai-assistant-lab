# Merchant AI Assistant Lab

Laboratorio educativo para estudiar arquitectura de agentes de IA aplicados a un escenario fintech/comercios.

## Problema de negocio

Un comercio necesita hacer preguntas en lenguaje natural sobre su operación diaria:

- ¿Cuánto vendí hoy?
- ¿Cuándo me llega el abono?
- ¿Cómo hago una devolución?
- ¿Qué hago si el datáfono no funciona?

El sistema debe diferenciar tres tipos de consulta:

1. **Preguntas operativas (datos vivos)** → se resuelven con *tools* que consultan sistemas reales.
2. **Preguntas documentales** → se resuelven con RAG sobre manuales y políticas.
3. **Preguntas no soportadas** → se responde de forma controlada, sin inventar información.

## Arquitectura inicial

```
Client
  → ChatController        (com.merchant.ai.chat)
  → AssistantService      (com.merchant.ai.assistant)
  → IntentRouter          (com.merchant.ai.assistant)
  → Tools / RAG           (com.merchant.ai.tools / com.merchant.ai.rag)
  → Response
```

En la etapa 5 el asistente consulta varias fuentes en paralelo para explicar abonos (`SETTLEMENT_EXPLANATION`), con timeouts, resiliencia y respuestas parciales si alguna tool falla.

En la etapa 6 cada `/chat` genera un `AgentTrace` con intención, tools usadas, documentos RAG, latencia y estado — además de métricas Micrometer y logs JSON estructurados.

En la etapa 7 el proyecto se conteneriza (Docker multi-stage) y se documenta el despliegue mínimo en AWS (ECR, ECS Fargate, ALB, CloudWatch, Secrets Manager). Ver [README_AWS.md](README_AWS.md).

En la etapa 8 los documentos RAG se externalizan a **S3** con convenciones empresariales (entorno `dev`, `infra/`, runbooks). Ver [README_ETAPA8.md](README_ETAPA8.md) y [docs/runbooks/deploy-dev.md](docs/runbooks/deploy-dev.md).

**Aprendizajes, errores y estudio:** [docs/APRENDIZAJES_Y_HALAZGOS.md](docs/APRENDIZAJES_Y_HALAZGOS.md)

## Estructura de paquetes

```
com.merchant.ai
├── chat            → Controladores HTTP del chat
├── assistant       → Orquestación y routing de intenciones
├── tools           → Consultas operativas con datos vivos
├── rag             → Recuperación documental
├── observability   → Health checks y métricas
└── config          → Configuración de beans y propiedades
```

## Tecnologías usadas

| Tecnología | Uso |
|---|---|
| Java 21 | Lenguaje base |
| Spring Boot 3.4.x | Framework de aplicación |
| Maven | Gestión de dependencias y build |
| Spring Web | REST API |
| Spring Validation | Validación de requests (`@Valid`, `@NotBlank`, `@Size`) |
| Spring AI 1.0 + OpenAI | Clasificación de intenciones con LLM |
| Resilience4j | Retry, circuit breaker y resiliencia en tools |
| CompletableFuture + ThreadPool | Consultas paralelas con timeouts |
| Spring Boot Actuator + Micrometer | Health, métricas y observabilidad técnica |
| Logs JSON estructurados (Logstash) | Trazabilidad por `correlationId` y `conversationId` |
| Docker + Docker Compose | Contenedor multi-stage + PostgreSQL local |
| AWS (ECR, ECS, ALB, CloudWatch) | Despliegue mínimo documentado en `README_AWS.md` |
| JUnit 5 + MockMvc | Tests de endpoints y router |

## Conceptos para estudiar

- **Spring Boot auto-configuración**: cómo el framework arranca y configura beans automáticamente.
- **Component scanning**: `@SpringBootApplication` detecta componentes en `com.merchant.ai` y subpaquetes.
- **REST controllers**: `@RestController` + `@GetMapping` para exponer endpoints HTTP.
- **Java records**: DTOs inmutables concisos (`HealthResponse`).
- **application.yml**: configuración externa desacoplada del código.
- **@WebMvcTest**: tests de capa web aislados sin levantar el contexto completo.

## Cómo ejecutar

### Requisitos

- Java 21+
- Maven 3.9+ (o usar el wrapper incluido)

### Arrancar la aplicación

```bash
./mvnw spring-boot:run
```

En Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

### Probar el health endpoint

```bash
curl http://localhost:8080/health/simple
```

Respuesta esperada:

```json
{"status":"UP"}
```

### Probar el chat endpoint

```bash
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: application/json" \
  -d '{"merchantId":"merchant-001","message":"¿Cuánto vendí hoy?"}'
```

Respuesta esperada:

```json
{
  "conversationId": "uuid-generado",
  "answer": "Hoy vendiste $1500000.00 COP en 42 transacciones.",
  "intent": "SALES_QUERY",
  "source": "TOOL"
}
```

Otros ejemplos:

```bash
# Abono / liquidación
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: application/json" \
  -d '{"merchantId":"merchant-001","message":"¿Cuándo me llega el abono?"}'

# Consulta documental
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: application/json" \
  -d '{"merchantId":"merchant-001","message":"¿Cómo hago una devolución?"}'

# No soportado
curl -X POST http://localhost:8080/chat \
  -H "Content-Type: application/json" \
  -d '{"merchantId":"merchant-001","message":"Hola"}'
```

### Activar Spring AI (opcional)

```powershell
$env:OPENAI_API_KEY = "sk-..."
$env:MERCHANT_AI_ENABLED = "true"
.\mvnw.cmd spring-boot:run
```

Sin esas variables, el sistema usa el **fallback** con router por keywords (Etapa 1–2).

### Ejecutar tests

```bash
./mvnw test
```

Los tests **no llaman a OpenAI**: mockean `LlmIntentClassifier` y verifican el fallback.

## Roadmap por etapas

| Etapa | Contenido |
|---|---|
| **0** | Base del proyecto, health endpoint, estructura de paquetes |
| **1** | Chat endpoint + routing básico de intenciones |
| **2** | Tools simuladas para ventas y abonos |
| **3** | Agente básico con Spring AI + fallback |
| **4** | RAG básico con documentos Markdown |
| **5** (actual) | Concurrencia, resiliencia y análisis paralelo de abonos |
| 6 | Base de datos + JPA |
| 7 | RAG con pgvector + embeddings |
| 8 | Observabilidad (Actuator, Micrometer) |
| 7 | Docker + despliegue AWS (README_AWS.md) |
| 8 | S3 para documentos RAG ([README_ETAPA8.md](README_ETAPA8.md)) |
| 9 | Secrets Manager + Bedrock (próxima) |

---

## Guía de estudio — Etapa 1

### Qué se construyó

- `POST /chat` que recibe `merchantId` y `message`
- `ChatController` como capa HTTP delgada
- `AssistantService` que orquesta el flujo y genera `conversationId`
- `IntentRouter` que clasifica intenciones por keywords en español
- `IntentType` enum con 4 intenciones: ventas, abonos, documentación y no soportado
- Validaciones en `ChatRequest` con Bean Validation
- Tests del router y del controller (clasificación + validación)

### Controller vs Service

| Capa | Responsabilidad | En este proyecto |
|---|---|---|
| **Controller** | Recibir HTTP, validar formato, delegar | `ChatController` recibe JSON, aplica `@Valid`, llama al servicio |
| **Service** | Lógica de negocio y orquestación | `AssistantService` clasifica intención, construye respuesta |

El controller **no decide** qué intención es. Solo traduce HTTP ↔ objetos Java.

### DTOs

- `ChatRequest` — lo que entra (record con validaciones)
- `ChatResponse` — lo que sale (record con `conversationId`, `answer`, `intent`, `source`)

Los records mantienen el contrato HTTP explícito e inmutable.

### Validación

```java
@NotBlank String merchantId
@NotBlank @Size(max = 500) String message
```

Spring valida automáticamente con `@Valid` en el controller. Si falla → HTTP 400 sin ejecutar lógica de negocio.

### Routing simple

`IntentRouter` busca keywords en el mensaje (case-insensitive):

| Keywords | Intent |
|---|---|
| vender, vendí, ventas | `SALES_QUERY` |
| abono, pagar, pago, liquidación | `SETTLEMENT_QUERY` |
| devolución, datáfono, política | `KNOWLEDGE_QUERY` |
| otro | `UNSUPPORTED` |

Es un **router determinístico**: misma entrada → misma salida. Sin IA, sin embeddings.

### Preguntas de entrevista

1. ¿Por qué separar Controller y Service?
2. ¿Dónde pondrías la validación: controller, DTO o service?
3. ¿Qué ventaja tiene un enum `IntentType` frente a strings sueltos?
4. ¿Cómo evolucionarías este router cuando llegue un LLM?
5. ¿Por qué devolver `source: "FAKE_ROUTER"` en la respuesta?
6. ¿Qué tests harías primero: del router o del controller?
7. ¿Qué pasa si un mensaje contiene keywords de dos categorías?

### Qué limitaciones tiene este enfoque sin LLM

- **Sin comprensión real del lenguaje**: "¿Cuánto facturé?" no matchea si no tiene las keywords exactas
- **Sin sinónimos ni typos**: "reembolso" no activa `KNOWLEDGE_QUERY` (solo "devolución")
- **Sin contexto conversacional**: cada mensaje se evalúa aislado
- **Prioridad fija**: si un mensaje tiene keywords de ventas y abonos, gana la primera regla
- **Sin datos reales**: las respuestas son placeholders, no consultan tools ni RAG
- **Mantenimiento manual**: cada nueva intención requiere agregar keywords a mano

Estas limitaciones son exactamente lo que las etapas futuras resolverán: tools para datos vivos, RAG para documentación y Spring AI para clasificación semántica.

---

## Guía de estudio — Etapa 2

### Qué se construyó

- `SalesTool` y `SettlementTool` como interfaces en `com.merchant.ai.tools`
- `FakeSalesTool` y `FakeSettlementTool` como implementaciones simuladas
- `SalesData` y `SettlementData` como records de respuesta
- `AssistantService` orquesta: clasifica intención → llama la tool correcta → formatea respuesta
- `source: "TOOL"` cuando la respuesta viene de datos operativos
- Tests unitarios de `AssistantService` con mocks de las tools

### Flujo actualizado

```
POST /chat
  → ChatController
  → AssistantService
  → IntentRouter (clasifica)
  → SalesTool / SettlementTool (si aplica)
  → ChatResponse (answer + source)
```

### Qué es una tool en un agente

Una **tool** es una capacidad concreta que el agente puede invocar para obtener datos o ejecutar acciones:

| Tool | Qué hace |
|---|---|
| `SalesTool` | Consulta ventas de un comercio |
| `SettlementTool` | Consulta estado de abonos/liquidaciones |

El agente (o el `AssistantService`) **decide cuándo** llamar cada tool según la intención. La tool **no sabe** de HTTP ni de lenguaje natural — solo ejecuta su operación y devuelve datos estructurados.

### Por qué el LLM no debe consultar directamente la base de datos

1. **Seguridad**: un LLM podría generar SQL peligroso o acceder a datos de otros comercios
2. **Control**: las tools exponen operaciones acotadas (`getSales(merchantId, period)`) con validación y permisos
3. **Auditabilidad**: cada llamada a tool se puede loguear, medir y restringir
4. **Estabilidad**: la BD cambia; las tools encapsulan el contrato estable
5. **Separación de responsabilidades**: el LLM razona en lenguaje natural; las tools acceden a sistemas

Patrón: **LLM decide → Tool ejecuta → LLM formatea respuesta**.

### Diferencia entre tool y service tradicional

| Aspecto | Service tradicional | Tool (en agente) |
|---|---|---|
| **Quién lo llama** | Otros servicios o controllers | El orquestador del agente según intención |
| **Contrato** | Métodos de negocio internos | Operación acotada, nombre descriptivo para el agente |
| **Propósito** | Lógica de dominio general | Capacidad específica que el agente "sabe usar" |
| **Reemplazo** | Cambia implementación interna | Se puede cambiar `FakeSalesTool` → `ApiSalesTool` sin tocar el agente |
| **Exposición** | Interno al sistema | Conceptualmente "visible" para el agente/LLM |

En la práctica, una tool **puede ser** un `@Service` o `@Component` con interfaz — la diferencia es **arquitectónica**: está diseñada para ser invocada como capacidad del agente, no como endpoint HTTP.

### Cómo explicarlo en entrevista fintech

> "En un asistente para comercios, separo la decisión de la ejecución. El `IntentRouter` clasifica la pregunta y el `AssistantService` invoca la tool correcta — `SalesTool` para ventas, `SettlementTool` para abonos.
>
> Las tools tienen interfaz y una implementación fake que luego reemplazo por una API real del core bancario. El LLM nunca toca la base de datos directamente: solo decide qué tool llamar, y la tool aplica controles de acceso, valida el `merchantId` y devuelve datos estructurados.
>
> El campo `source: TOOL` en la respuesta indica que la data viene de un sistema operativo, no de un placeholder ni de documentación."

### Preguntas de entrevista

1. ¿Por qué las tools tienen interfaz?
2. ¿Qué pasa si cambias `FakeSalesTool` por una API REST real?
3. ¿Por qué `source` cambia de `FAKE_ROUTER` a `TOOL`?
4. ¿Dónde validarías que un comercio solo consulte sus propios datos?
5. ¿Cuántas tools expondrías a un LLM en producción?

### Próxima evolución

| Etapa | Cambio |
|---|---|
| 4 | `FakeSalesTool` lee de PostgreSQL con JPA |
| 5 | RAG para `KNOWLEDGE_QUERY` |
| 6 | Tool calling nativo con Spring AI |

---

## Guía de estudio — Etapa 3

### Qué se construyó

- Integración **Spring AI 1.0** con OpenAI (`spring-ai-starter-model-openai`)
- API key por variable de entorno `OPENAI_API_KEY` (sin secretos en código)
- Activación explícita con `MERCHANT_AI_ENABLED=true`
- `LlmIntentClassifier` + `OpenAiIntentClassifier` — LLM clasifica la intención
- `AiAssistantService` — orquesta LLM + invoca tools desde Java
- `KeywordAssistantService` — fallback sin IA (router por keywords)
- `AssistantService` — fachada que elige AI o fallback
- System prompt con reglas de negocio y seguridad
- Tests con mocks de IA y prueba de fallback

### Flujo con IA activa

```
POST /chat
  → AssistantService (fachada)
  → AiAssistantService
  → OpenAiIntentClassifier (LLM clasifica intent)
  → SalesTool / SettlementTool (invocadas desde código)
  → ChatResponse (source: TOOL o LLM)
```

### Flujo fallback (sin API key)

```
POST /chat
  → AssistantService
  → KeywordAssistantService
  → IntentRouter (keywords)
  → tools / respuesta controlada
  → source: FAKE_ROUTER o TOOL
```

### Qué es un agente

Un **agente** es un sistema que:
1. **Percibe** input (pregunta del comercio)
2. **Razona** qué hacer (clasificar intención con LLM o reglas)
3. **Actúa** invocando tools o generando respuesta
4. **Responde** con datos verificables

En este lab, el agente no es solo el LLM: es `AssistantService` + classifier + tools.

### Qué es tool calling

**Tool calling** es cuando el LLM decide invocar una función externa (`getSales`, `getSettlements`) en lugar de inventar la respuesta.

En esta etapa usamos un enfoque híbrido:
- **LLM-assisted router**: el LLM solo clasifica el `IntentType`
- **Tools desde código**: Java invoca `SalesTool` / `SettlementTool` con el `merchantId` validado

Ventaja: control total sobre qué datos se consultan y cómo se formatean (sin alucinaciones en cifras).

### Qué es el prompt de sistema

El **system prompt** son instrucciones fijas que guían al LLM antes de ver la pregunta del usuario:

```
- No inventar datos financieros
- Para ventas → SalesTool
- Para abonos → SettlementTool
- Si no hay datos → decir que no se pudo consultar
- No responder sobre otros comercios
```

Está en `SystemPrompts.INTENT_CLASSIFIER` y se envía en cada clasificación.

### Por qué no se deben inventar datos

En fintech, un monto inventado por el LLM puede causar:
- Decisiones operativas incorrectas del comercio
- Pérdida de confianza
- Riesgo regulatorio

Por eso las respuestas con cifras vienen de **tools** (`source: TOOL`), no del LLM libre.

### Riesgos con LLMs

| Riesgo | Mitigación en el lab |
|---|---|
| **Alucinaciones** | Cifras solo desde tools |
| **Prompt injection** | System prompt + validación de merchantId |
| **Data leakage** | Tools filtran por `merchantId` |
| **Costo/latencia** | Fallback sin LLM; `temperature: 0` |
| **Dependencia externa** | Fallback a keyword router |
| **Respuestas no determinísticas** | Parser robusto + enum fijo |

### Preguntas de entrevista tipo Bold

1. ¿Cómo evitarías que un LLM invente saldos bancarios?
2. ¿Por qué separar clasificación LLM de ejecución de tools?
3. ¿Qué pasa si OpenAI está caído?
4. ¿Dónde guardarías la API key en producción AWS?
5. ¿Cómo testearías un agente sin llamar al LLM real?
6. ¿Qué es tool calling y cuándo lo usarías vs RAG?
7. ¿Cómo impedirías que un comercio consulte datos de otro?
8. ¿Qué métricas monitorearías del agente en producción?

### Cómo explicarlo en entrevista

> "Integré Spring AI con un enfoque controlado: el LLM solo clasifica la intención con un system prompt estricto. Las tools se invocan desde Java con el merchantId del request, nunca desde SQL generado por el modelo.
>
> Si no hay API key, el sistema cae automáticamente al router por keywords. Los tests mockean el clasificador LLM, así el CI no depende de OpenAI.
>
> Las cifras siempre vienen de tools con `source: TOOL`. El LLM no formatea montos libremente para evitar alucinaciones en un contexto fintech."

---

## Guía de estudio — Etapa 4

### Qué se construyó

- Documentos Markdown en `docs/`: devoluciones, datáfono, abonos
- `KnowledgeDocument` y `DocumentChunk` — modelo de conocimiento
- `KnowledgeIngestionService` — carga y trocea documentos al arrancar
- `KnowledgeSearchService` — interfaz de búsqueda
- `KeywordKnowledgeSearchService` — búsqueda por keywords (v1)
- `EmbeddingService` + `VectorKnowledgeSearchService` — contratos para pgvector (futuro)
- `RagAnswerService` — genera respuesta + `sourceDocuments`
- Integración en `KNOWLEDGE_QUERY` con `source: RAG`
- `ChatResponse.sourceDocuments` — trazabilidad de fuentes

### Flujo RAG

```
KNOWLEDGE_QUERY detectado
  → RagAnswerService
  → KnowledgeSearchService.search(query, topK)
  → chunks relevantes
  → respuesta + sourceDocuments
```

Si no hay chunks → `"No encontré información suficiente"`.

### Ejemplo de respuesta

```json
{
  "conversationId": "uuid...",
  "answer": "## ¿Cómo hago una devolución?\n\nPara procesar una devolución...",
  "intent": "KNOWLEDGE_QUERY",
  "source": "RAG",
  "sourceDocuments": ["Política de devoluciones"]
}
```

### Qué es RAG

**RAG (Retrieval-Augmented Generation)** combina:

1. **Retrieval** — buscar documentos relevantes
2. **Augmented** — enriquecer el contexto del modelo (o respuesta directa)
3. **Generation** — generar respuesta basada en esos documentos

En v1 recuperamos chunks y devolvemos su contenido directamente (sin LLM generador), lo que reduce alucinaciones.

### Diferencia entre RAG y tool

| Aspecto | Tool | RAG |
|---|---|---|
| **Datos** | Vivos, cambian en tiempo real | Documentación estática |
| **Ejemplo** | "¿Cuánto vendí hoy?" | "¿Cómo hago una devolución?" |
| **Fuente** | API / BD operativa | Manuales, políticas, FAQs |
| **Respuesta** | Cifras actuales | Procedimientos y reglas |
| **source** | `TOOL` | `RAG` |

### Qué son embeddings

Un **embedding** es una representación numérica (vector) del significado de un texto. Textos similares → vectores cercanos en el espacio.

Futuro con pgvector:

```
"¿Cómo devolver un producto?"  →  vector [0.12, 0.45, ...]
chunk de devoluciones.md       →  vector [0.11, 0.44, ...]  ← similar
```

### Qué es vector search

**Vector search** encuentra los documentos más similares semánticamente usando distancia coseno o euclidiana. Supera keywords cuando el usuario no usa las palabras exactas del documento.

Configuración futura: `topK=3` — los 3 chunks más similares.

### Cuándo usar RAG y cuándo no

| Usar RAG | No usar RAG |
|---|---|
| Políticas, manuales, FAQs | Datos en tiempo real (ventas, saldos) |
| Procedimientos estables | Transacciones que cambian cada segundo |
| "¿Cómo hago X?" | "¿Cuánto vendí hoy?" |
| Información pública del producto | Datos privados de otros comercios |

### Preguntas de entrevista

1. ¿Qué es RAG y por qué no reemplaza a las tools?
2. ¿Por qué devolver `sourceDocuments`?
3. ¿Qué limitaciones tiene búsqueda por keywords vs embeddings?
4. ¿Cómo evitar que el LLM invente al responder con RAG?
5. ¿Dónde almacenarías vectores en producción?
6. ¿Qué es chunking y por qué importa?
7. ¿Cómo actualizarías la base de conocimiento sin downtime?
8. ¿RAG o fine-tuning para políticas de devolución?

### Cómo explicarlo en entrevista

> "Para preguntas documentales implementé RAG sobre Markdown local. Al arrancar, `KnowledgeIngestionService` trocea los documentos y `KeywordKnowledgeSearchService` busca por keywords. Solo se activa en `KNOWLEDGE_QUERY`.
>
> La respuesta incluye `sourceDocuments` para trazabilidad. Si no hay match, respondo controladamente sin inventar.
>
> Diseñé interfaces (`KnowledgeSearchService`, `EmbeddingService`) para migrar a pgvector + Spring AI embeddings sin cambiar `RagAnswerService`."

---

## Guía de estudio — Etapa 5

### Qué se construyó

- Nuevo intent `SETTLEMENT_EXPLANATION` para *"¿Por qué no me llegó el abono?"*
- `MerchantStatusTool` + `FakeMerchantStatusTool`
- `ParallelSettlementAnalyzer` — consulta en paralelo `SalesTool`, `SettlementTool` y `MerchantStatusTool`
- `CompletableFuture` + `ThreadPoolTaskExecutor` dedicado
- Timeouts por tool (`orTimeout` + `merchant.parallel.tool-timeout-ms`)
- `ResilientToolExecutor` con Resilience4j (retry + circuit breaker)
- `ChatResponse.partialData` cuando alguna fuente falla
- `source: PARALLEL` para respuestas agregadas

### Flujo paralelo

```
SETTLEMENT_EXPLANATION
  → ParallelSettlementAnalyzer
  → CompletableFuture (3 tools en paralelo)
  → ResilientToolExecutor (retry + circuit breaker)
  → timeout por tool
  → respuesta agregada o parcial
```

### Qué problema de concurrencia resolvimos

Una pregunta de explicación necesita **3 fuentes independientes**. En serie:

```
SalesTool (500ms) + SettlementTool (500ms) + MerchantStatusTool (500ms) = 1500ms
```

En paralelo con pool de 3 hilos:

```
max(500ms, 500ms, 500ms) ≈ 500ms
```

### CompletableFuture

```java
CompletableFuture<ToolResult<SalesData>> salesFuture =
    CompletableFuture.supplyAsync(() -> fetchSales(), executor)
        .orTimeout(2000, TimeUnit.MILLISECONDS)
        .exceptionally(ex -> ToolResult.failure("SalesTool", ex.getMessage()));
```

- `supplyAsync` — ejecuta en otro hilo
- `orTimeout` — cancela si tarda demasiado
- `exceptionally` — convierte error en resultado controlado
- `join` — espera sin propagar excepción al caller

### Thread pools

`ThreadPoolTaskExecutor` con 3 hilos core/max para no crear un hilo nuevo por request:

```java
executor.setCorePoolSize(3);
executor.setMaxPoolSize(3);
executor.setThreadNamePrefix("settlement-analysis-");
```

Evita agotar recursos bajo carga.

### Timeouts

Cada tool tiene timeout individual. Si `MerchantStatusTool` tarda 3s y el timeout es 500ms:

- Esa tool falla de forma aislada
- Las otras siguen
- Respuesta parcial con `partialData: true`
- La aplicación **no cae**

### Resiliencia (Resilience4j)

| Mecanismo | Para qué |
|---|---|
| **Retry** | Reintentar fallos transitorios (max 2 intentos) |
| **Circuit Breaker** | Si una tool falla mucho, deja de llamarla temporalmente |
| **Timeout** | No esperar indefinidamente |

### Fallos parciales

| Escenario | `partialData` | Respuesta |
|---|---|---|
| 3/3 tools OK | `false` | Análisis completo |
| 1-2 tools fallan | `true` | Análisis parcial + qué falló |
| 3/3 tools fallan | `false` | Error controlado, sin inventar datos |

### Ejemplo de respuesta

```json
{
  "intent": "SETTLEMENT_EXPLANATION",
  "source": "PARALLEL",
  "partialData": true,
  "answer": "Análisis parcial del abono...\nVentas recientes: no disponible..."
}
```

### Preguntas de entrevista

1. ¿Por qué usar `CompletableFuture` en lugar de llamadas secuenciales?
2. ¿Qué pasa si una tool es lenta y otra rápida?
3. ¿Por qué un thread pool dedicado y no `ForkJoinPool.commonPool()`?
4. ¿Cómo evitar que un timeout en una tool tumbe toda la respuesta?
5. ¿Qué es un circuit breaker y cuándo abre?
6. ¿Cuándo usar retry y cuándo no en APIs financieras?
7. ¿Qué significa `partialData=true` para el usuario final?

### Cómo explicarlo en entrevista

> "Para explicar por qué no llegó un abono necesito ventas, liquidación y estado del comercio. Las consulto en paralelo con `CompletableFuture` y un `ThreadPoolTaskExecutor` de 3 hilos.
>
> Cada tool tiene timeout individual y está envuelta con Resilience4j: retry para fallos transitorios y circuit breaker para proteger el sistema. Si una fuente falla, respondo parcialmente con `partialData=true` en lugar de inventar datos o caer con error 500.
>
> Si todas fallan, devuelvo un mensaje controlado. El usuario sabe qué información está disponible y qué no."

---

## Guía de estudio — Etapa 6

### Qué se construyó

- **Spring Boot Actuator** — `GET /actuator/health`, `GET /actuator/metrics`
- **Micrometer** — métricas `agent.chat.requests` y `agent.chat.latency` por intent/source/status
- **Logs JSON estructurados** — formato Logstash en consola (`logging.structured.format.console: logstash`)
- **Correlation ID** — header `X-Correlation-Id` (generado o propagado) en cada request
- **`AgentTrace`** — modelo persistible (in-memory por ahora, listo para JPA en etapa 7)
- **`AgentTraceService`** — registra cada `/chat` y expone consulta por `conversationId`
- **`GET /agent-traces/{conversationId}`** — auditoría de qué hizo el agente

### Flujo de observabilidad

```
POST /chat
  → CorrelationIdFilter (X-Correlation-Id + MDC)
  → AssistantService
  → ChatResponse
  → AgentTraceService.recordSuccess()
      → AgentTrace (repository in-memory)
      → AgentMetrics (Micrometer)
      → Log JSON estructurado
```

### Campos del AgentTrace

| Campo | Ejemplo | Para qué sirve |
|---|---|---|
| `conversationId` | UUID del chat | Reconstruir la conversación |
| `correlationId` | header HTTP | Seguir un request entre servicios |
| `merchantId` | `merchant-001` | Segmentar por comercio |
| `intent` | `SALES_QUERY` | Qué entendió el agente |
| `source` | `TOOL` / `RAG` / `LLM` / `FALLBACK` | Cómo generó la respuesta |
| `toolsCalled` | `["SalesTool"]` | Qué APIs consultó |
| `ragUsed` | `true` | Si usó conocimiento documental |
| `sourceDocuments` | `["docs/devoluciones.md"]` | Trazabilidad RAG |
| `latencyMs` | `120` | Tiempo de respuesta del agente |
| `status` | `SUCCESS` / `CONTROLLED` / `ERROR` | Resultado real |
| `errorCode` | `UNSUPPORTED_INTENT` | Por qué falló de forma controlada |
| `modelName` | `gpt-4o-mini` | Modelo usado (si hubo LLM) |
| `estimatedTokens` | `85` | Estimación de costo (si aplica) |

### Observabilidad tradicional vs observabilidad de agentes

| Tradicional | Agente |
|---|---|
| ¿El endpoint respondió 200? | ¿Qué **intent** detectó? |
| Latencia HTTP | ¿Usó **tool**, **RAG** o **LLM**? |
| CPU / memoria | ¿Qué **documentos** citó? |
| Logs genéricos | ¿Hubo **error controlado** o datos parciales? |

Un agente puede responder 200 con información incompleta (`partialData=true`) o con un mensaje controlado (`UNSUPPORTED`). Sin `AgentTrace`, parece que "funcionó" cuando en realidad no resolvió la consulta.

### Logs, métricas y trazas

| Pilar | Implementación | Cuándo mirarlo |
|---|---|---|
| **Logs** | JSON + MDC (`correlationId`, `conversationId`) | Debugging de un caso puntual |
| **Métricas** | Micrometer counters/timers | Dashboards y alertas en producción |
| **Trazas** | `AgentTrace` por conversación | Auditoría y soporte al comercio |

### Qué mirar cuando un agente responde mal

1. **`GET /agent-traces/{conversationId}`** — intent, source, tools, documentos, errorCode
2. **Logs** — buscar `agent_chat_completed` con el `correlationId` del request
3. **`GET /actuator/metrics/agent.chat.requests`** — ¿sube `CONTROLLED` o `ERROR`?
4. **`latencyMs`** — ¿timeout en tools paralelas?

### Qué métricas importan en producción

| Métrica | Alerta sugerida |
|---|---|
| `agent.chat.requests{status=ERROR}` | Errores inesperados |
| `agent.chat.requests{status=CONTROLLED}` | Muchas consultas no resueltas |
| `agent.chat.latency` p95 | Degradación de experiencia |
| `agent.chat.requests{source=RAG}` vs `{source=TOOL}` | Balance de uso |
| `agent.chat.requests{intent=UNSUPPORTED}` | Gaps de producto / entrenamiento |

### Endpoints nuevos

```bash
# Salud técnica (Actuator)
curl http://localhost:8080/actuator/health

# Métricas disponibles
curl http://localhost:8080/actuator/metrics

# Métrica del agente
curl http://localhost:8080/actuator/metrics/agent.chat.requests

# Traza de una conversación
curl http://localhost:8080/agent-traces/{conversationId}

# Correlation ID opcional
curl -H "X-Correlation-Id: mi-traza-123" -X POST http://localhost:8080/chat ...
```

### Preguntas de entrevista

1. ¿Por qué un 200 OK no basta para saber si el agente funcionó bien?
2. ¿Qué diferencia hay entre `correlationId` y `conversationId`?
3. ¿Por qué guardar `sourceDocuments` en la traza?
4. ¿Qué es un error controlado (`CONTROLLED`) vs un error técnico (`ERROR`)?
5. ¿Qué métricas alertarías en un agente de soporte a comercios?
6. ¿Cómo evolucionarías `InMemoryAgentTraceRepository` a PostgreSQL?

### Cómo explicarlo en entrevista

> "Además del health check HTTP, registro un `AgentTrace` por cada `/chat` con intent, fuente (tool/RAG/LLM/fallback), tools llamadas, documentos RAG, latencia y estado. Propago un `correlationId` por header para correlacionar logs JSON.
>
> Publico métricas Micrometer (`agent.chat.requests`, `agent.chat.latency`) en Actuator. Así detecto si el agente responde 200 pero con datos parciales o consultas no soportadas — algo que el status HTTP solo no revela."

---

## Guía de estudio — Etapa 7

### Qué se construyó

- **Dockerfile multi-stage** — build con JDK 21, runtime con JRE + `curl` para health checks
- **`docker-compose.yml`** — Agent Service + PostgreSQL 16
- **`application-aws.yml`** — perfil cloud con env vars, DataSource, probes, logs JSON
- **`.env.example`** — plantilla de variables
- **`ecs-task-definition.example.json`** — ejemplo de task Fargate
- **`README_AWS.md`** — guía completa de despliegue manual en AWS

### Probar localmente

```bash
docker compose up --build
curl http://localhost:8080/actuator/health
```

### ECS vs Lambda

| | ECS Fargate | Lambda |
|---|---|---|
| Modelo | Contenedor long-running | Función por invocación |
| HTTP | Servidor siempre activo (Spring Boot) | API Gateway + Lambda |
| Cold start | Mínimo tras deploy | Puede haber latencia en frío |
| Estado | Memoria entre requests (traces in-memory) | Stateless por invocación |
| Este agente | **Encaja** (Spring Boot, threads, CompletableFuture) | Requiere re-arquitectura |

Un agente Spring Boot con thread pools y Resilience4j encaja mejor en **ECS** que en Lambda.

### ECR

Registro privado de imágenes Docker en AWS. Flujo: `docker build` → `docker tag` → `docker push` → ECS usa la imagen.

### CloudWatch

- **Logs:** stdout del contenedor → driver `awslogs` → Log groups
- **Métricas:** CPU/memoria ECS; métricas custom vía Micrometer (futuro: export a CloudWatch)

### Secrets Manager

Almacena secretos fuera del código y del task definition en texto plano. ECS inyecta `OPENAI_API_KEY` y `DATABASE_PASSWORD` como variables de entorno en runtime.

### S3

Object storage para documentos RAG. En MVP van en la imagen; en producción se sincronizan desde un bucket.

### RDS

PostgreSQL administrado. Opcional para persistir `AgentTrace`. El perfil `aws` ya configura JDBC para health check de base de datos.

### Qué significa desplegar un agente en cloud

No es solo "subir un JAR". Implica:

1. **Contenedor** reproducible (Dockerfile)
2. **Configuración** por entorno (env vars, Secrets Manager)
3. **Red** (ALB, security groups, HTTPS)
4. **Observabilidad** (CloudWatch, health checks)
5. **Secretos** fuera del repo (OpenAI key)
6. **Datos** (S3 docs, RDS traces) separados del código

### Preguntas de entrevista

1. ¿Por qué ECS Fargate y no Lambda para este agente?
2. ¿Qué guardarías en Secrets Manager vs variables de entorno normales?
3. ¿Cómo expondrías `/chat` a internet de forma segura?
4. ¿Dónde verías logs si un comercio reporta una respuesta incorrecta?
5. ¿Qué pasa si RDS cae pero el agente sigue respondiendo?
6. ¿Cómo actualizarías la imagen sin downtime? (rolling deploy ECS)
7. ¿Qué costos te preocuparían en un MVP con 100 comercios?

### Cómo explicarlo en entrevista

> "Contenericé el agente con Docker multi-stage y perfil `aws` configurado por variables de entorno. Localmente uso docker-compose con PostgreSQL. En AWS la imagen va a ECR, el servicio corre en ECS Fargate detrás de un ALB, los logs JSON van a CloudWatch y la API key de OpenAI vive en Secrets Manager. Los documentos RAG pueden estar en S3 y RDS queda listo para persistir trazas cuando evolucione el repositorio."
