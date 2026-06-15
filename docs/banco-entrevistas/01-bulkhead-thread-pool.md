# Ficha 01 — Thread pool dedicado vs `ForkJoinPool.commonPool()` (Bulkhead)

**Bloque:** Concurrencia · **Anclado a:** `config/AsyncConfiguration.java`, `assistant/ParallelSettlementAnalyzer.java`

**Concepto en una frase:** un pool dedicado es un grupo de hilos *aislado* para una funcionalidad; el `commonPool()` es UN pool compartido por toda la JVM.

### Respuesta estructurada (6 partes)

1. **Problema.** El análisis de abonos consulta 3 tools en paralelo. Esas llamadas son **I/O-bound** (esperan red/BD), no CPU. En el `commonPool()` —compartido por toda la app (parallel streams, otros `CompletableFuture`…)— los hilos se quedan bloqueados esperando.
2. **Riesgo.** **Thread starvation / "noisy neighbor":** una tool lenta del core bancario llena el pool compartido y degrada partes de la app *sin relación*. Radio de explosión = todo el sistema.
3. **Atributos de calidad.** Reliability/Resiliencia (aislamiento), Performance/Throughput (paralelismo), Observabilidad (hilos con nombre). Costo: Resource management (memoria por hilo).
4. **Solución (mi código).** Pool dedicado = **patrón Bulkhead** (mamparos estancos de un barco). `AsyncConfiguration`: `corePoolSize=maxPoolSize=3` (pool fijo), `queueCapacity=25` (cola + backpressure), `threadNamePrefix="settlement-analysis-"` (observabilidad). Si los abonos se saturan, el daño queda contenido a esa feature.
5. **Tradeoffs.** Cuesta memoria y hay que tunearlo. Para tareas CPU-bound cortas, el `commonPool` es más simple. Sizing: I/O-bound → más hilos que cores; CPU-bound → ~cores.
6. **Escalabilidad.** 3 hilos + cola 25 es un default de **laboratorio**, no para 100 comercios concurrentes. Para escalar: subir el pool (acotado por el downstream), política de rechazo/backpressure, y **escalar horizontal** (más pods en `infra/eks`). El sizing real sale de números de throughput.

### Frase de 30 segundos
> "Como las llamadas a las tools son I/O-bound, si las corro en el `commonPool` compartido los hilos se bloquean esperando y producen thread starvation en el resto de la app. Por eso uso un pool dedicado — el patrón Bulkhead, como los mamparos de un barco: si el análisis de abonos se satura, el daño queda contenido a esa funcionalidad y el resto del sistema sigue respondiendo."

### Términos clave para soltar
`Bulkhead Pattern` · `thread starvation` · `I/O-bound vs CPU-bound` · `backpressure` · `escalado horizontal`
