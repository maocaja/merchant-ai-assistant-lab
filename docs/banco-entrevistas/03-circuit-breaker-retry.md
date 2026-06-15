# Ficha 03 — Circuit Breaker + Retry (Resilience4j)

**Bloque:** Concurrencia / Microservicios · **Anclado a:** `assistant/ResilientToolExecutor.java`, `config/ResilienceConfiguration.java`, `application.yml`

**Concepto en una frase:** el circuit breaker *reacciona* a una tasa de fallos recientes y, al superarla, **corta** las llamadas (fail fast) para que la dependencia caída se recupere y no se arrastre todo el sistema.

### Máquina de estados
- **CLOSED** — normal, las llamadas pasan; cuenta fallos sobre una ventana.
- **OPEN** — toda llamada **falla al instante** (`CallNotPermittedException`), sin tocar el downstream → protege la dependencia y **libera hilos** (ver [ficha 01](01-bulkhead-thread-pool.md)).
- **HALF-OPEN** — deja pasar N llamadas de prueba; si pasan → CLOSED, si fallan → OPEN.

> No "anticipa" errores: **reacciona** a ellos. Es reactivo, no predictivo.

### Código — el patrón decorate (`ResilientToolExecutor`)
```java
Callable<T> retryable = Retry.decorateCallable(toolRetry, callable);              // retry POR DENTRO
Callable<T> resilient = CircuitBreaker.decorateCallable(circuitBreaker, retryable); // breaker POR FUERA
return resilient.call();
```
- **Orden:** breaker fuera, retry dentro. Si OPEN → falla rápido sin reintentar. Si CLOSED → corre el retry (hasta `maxAttempts`).
- **Nuance:** el breaker cuenta **la llamada completa** como 1 fallo, no cada reintento. Retry absorbe blips transitorios; el breaker reacciona a fallos *sostenidos*.
- **Un breaker por tool** (`salesTool`, `settlementTool`, `merchantStatusTool`) → aislamiento por dependencia.

### Config → comportamiento (`merchant.resilience.*`)
| Parámetro | Valor | Efecto |
|---|---|---|
| `retry.maxAttempts` | 2 | reintenta 1 vez |
| `retry.waitDurationMs` | 50 | espera 50ms entre intentos |
| `slidingWindowSize` | 10 | mira las últimas 10 llamadas |
| `failureRateThreshold` | 50% | abre si ≥5/10 fallan |
| `waitDurationInOpenState` | 5s | abierto 5s → luego HALF-OPEN |

### Fallback en este proyecto
No usa el `fallbackMethod` de Resilience4j. El fallo se propaga como `ToolExecutionException` → `ParallelSettlementAnalyzer` lo convierte en `ToolResult.failure` → **respuesta parcial** ("fallo-como-dato", [ficha 02](02-completablefuture-paralelismo.md)). Correcto para fintech: mejor "no disponible" que un monto inventado.

### ⚠️ Footgun en mi config
`slidingWindowSize=10` pero **falta `minimumNumberOfCalls`** → default = **100**. El breaker no evalúa la tasa hasta 100 llamadas registradas; con tráfico bajo casi nunca abriría. Fix: `minimumNumberOfCalls ≤ 10`.

### Operación en producción (¿y si abre y sigue abierto 3 horas?)
El breaker **no resuelve** el problema de fondo — solo protege la app (fail fast + respuestas parciales). Si el downstream está caído 3h, cicla `OPEN(5s)→HALF-OPEN(prueba falla)→OPEN…` indefinidamente, sin rendirse, y **no avisa a nadie**. Quien detecta es la capa de observabilidad:
- Resilience4j emite métricas/eventos de estado → Micrometer → `/actuator/prometheus` + `/actuator/circuitbreakerevents` → Prometheus/CloudWatch → Grafana.
- **Alerta** ("breaker OPEN > 2 min" / "spike de `CallNotPermittedException`") → paging (PagerDuty/Opsgenie) → **on-call/SRE**. Ese es "quién entra": un humano vía alerting, no el breaker.
- **Incidente:** detectar (alerta) → contener (ya lo hizo el breaker) → diagnosticar (traces + correlationId) → mitigar (escalar al equipo del downstream, rollback, feature flag/degradación) → recuperar (el breaker **cierra solo** cuando el downstream vuelve).
- **Gap en mi código:** tengo Micrometer + `/actuator/prometheus` pero aún no expongo el estado del breaker con alerta. El starter ya lo registra; falta dashboard + regla.

### Frase de 30 segundos
> "Cada tool va envuelta con Resilience4j: retry por dentro para fallos transitorios, circuit breaker por fuera para fallos sostenidos. Con ventana 10 y umbral 50%, si 5 de 10 fallan abre 5s — durante ese tiempo las llamadas fallan rápido con `CallNotPermittedException`, protegiendo la dependencia y liberando hilos. Luego prueba en half-open. El fallo se convierte en respuesta parcial, no en un 500."

### Términos clave
`fail fast` · `CallNotPermittedException` · `sliding window` · `failure rate threshold` · `half-open trial calls` · `minimumNumberOfCalls` · `decorate (retry inner / breaker outer)`
