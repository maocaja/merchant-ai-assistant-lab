# Ficha 02 — `CompletableFuture` y el paralelismo real (launch-all-then-join)

**Bloque:** Concurrencia · **Anclado a:** `assistant/ParallelSettlementAnalyzer.java` (`executeAsync`, `analyze`)

**Concepto en una frase:** un `CompletableFuture` es una *promesa* — un trabajo que corre en otro hilo y terminará después, con un valor o un error. Es **componible** (`.orTimeout`, `.handle`) sin bloquear.

### Los 3 métodos usados (líneas 79-96)
- **`supplyAsync(supplier, executor)`** — dispara el trabajo en MI pool dedicado (no el `commonPool`, ver [ficha 01](01-bulkhead-thread-pool.md)) y devuelve la promesa de inmediato.
- **`orTimeout(2s)`** — si la tool no respondió en 2s, la promesa se completa con `TimeoutException`.
- **`handle((result, ex) -> ...)`** — corre pase lo que pase; convierte *cualquier* fallo/timeout en un `ToolResult.failure(...)` controlado. **Eso habilita las respuestas parciales** (el error se vuelve dato, no excepción).

### La trampa de entrevista (launch-all-then-join)
`join()` **bloquea**. Si haces `join` justo después de cada `supplyAsync`, el siguiente future ni arranca → ejecución en **serie**.

| | Orden | Latencia |
|---|---|---|
| ❌ join inmediato | lanzar→esperar→lanzar→esperar | suma ≈ **1500ms** |
| ✅ launch-all-then-join | lanzar los 3 → esperar los 3 | max ≈ **500ms** |

`supplyAsync` dispara el trabajo al instante; lanzar los 3 primero los deja corriendo a la vez, y el `join` posterior solo recoge.

### 6 partes
1. **Problema.** Necesito 3 fuentes independientes sin sumar latencias.
2. **Riesgo.** En serie = 1500ms; y el fallo de una tool no debe tumbar la respuesta.
3. **Atributos.** Performance/Latencia, Reliability (timeout + fallo-como-dato), Maintainability (composición declarativa).
4. **Solución.** `supplyAsync` en pool dedicado → lanzo los 3 → `orTimeout` acota → `handle` convierte error en `ToolResult` → `join` recoge. Latencia = max, no suma.
5. **Tradeoffs.** Verboso y fácil de romper (el `join` prematuro). Para flujo secuencial no se necesita. Bloqueo el hilo del request en los `join` (para throughput extremo → reactivo/WebFlux).
6. **Escalabilidad.** El cuello de botella bajo carga no es esto, es el pool de 3 hilos (ficha 01).

### Frase de 30 segundos
> "Lanzo los 3 `supplyAsync` primero porque dispara los trabajos de inmediato y quedan corriendo a la vez. Si hiciera `join()` tras cada uno, como `join` bloquea, se serializaría: la latencia pasaría de max(tools) ≈ 500ms a la suma ≈ 1500ms. El `handle` convierte timeouts y errores en `ToolResult.failure`, lo que me da respuestas parciales en vez de un 500."

### Términos clave
`CompletableFuture` · `supplyAsync` (fire) · `join` (bloquea) · `orTimeout` · `handle` (éxito O error) · `fallo-como-dato` · `latencia = max vs suma`
