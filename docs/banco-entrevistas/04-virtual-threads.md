# Ficha 04 — Virtual Threads (Java 21)

**Bloque:** Concurrencia (síntesis) · **Anclado a:** `assistant/ParallelSettlementAnalyzer.java`, `config/AsyncConfiguration.java`

**Concepto en una frase:** hilos ligeros gestionados por la JVM (no por el SO) que hacen que **bloquear en I/O sea barato**, permitiendo millones de tareas concurrentes sobre pocos hilos reales.

### Conceptos base
- **I/O-bound:** la tarea se va casi todo el tiempo **esperando algo externo** (banco, BD, red). Como pedir domicilio: pides rápido, esperas 40 min. (vs **CPU-bound**: cocinas tú, activo todo el tiempo.) Las tools del proyecto son I/O-bound.
- **Platform thread:** wrapper 1:1 de un hilo del SO. Caro (~1MB stack), escaso (miles). Si está esperando I/O, **se queda parado ocupando el hilo del SO** → desperdicio. Por eso el pool de 3.
- **Virtual thread:** hilo ligero de la JVM. Baratísimo, millones posibles. **Necesita un carrier para ejecutarse.**
- **Carrier thread:** el platform thread real sobre el que corre un virtual thread (solo los hilos del SO corren en un core). Pocos (≈ #cores).

### El mecanismo (analogía del mesero)
- Mesero = **carrier** (real, escaso) · Mesa/pedido = **virtual thread** (barato, muchos).
- Virtual **montado** sobre carrier = el mesero atendiendo esa mesa.
- Mesa manda pedido a cocina (= **I/O, espera**) → virtual se **desmonta/aparca** → el carrier queda libre y monta **otro** virtual.
- Llega la comida (respuesta del banco) → el virtual aparcado lo **retoma cualquier carrier libre**.
- Resultado: pocos carriers atienden millones de virtual threads, porque **ninguno se queda parado esperando**.

> Clave: el platform thread del SO **nunca se desperdicia esperando** — en cuanto un virtual se bloquea, su carrier salta a otro.

### Cómo se usa (Java 21)
`Executors.newVirtualThreadPerTaskExecutor()` · `Thread.ofVirtual().start(...)` · Spring Boot 3.2+: `spring.threads.virtual.enabled=true`.

### ¿Reemplazarían mi diseño del pool de 3? (tradeoffs)
- **Sí podría:** cambiar el pool fijo por `newVirtualThreadPerTaskExecutor()` → cada tool I/O-bound en su propio virtual thread barato → escala a 100+ comercios sin la cola saturada.
- **Pero NO es gratis:**
  - Solo sirven para **I/O-bound**, no CPU-bound.
  - **Pierdo el backpressure** del pool acotado → podría mandar 1000 llamadas a un core bancario que aguanta 50. Sigo necesitando un límite (`Semaphore`/rate limiter/bulkhead), ahora para proteger al **downstream**, no a mis hilos.
  - **Pinning:** un virtual bloqueado dentro de `synchronized` queda clavado al carrier. Usar `ReentrantLock` alrededor de I/O.

### Frase de 30 segundos
> "Un platform thread es 1:1 con un hilo del SO: caro y escaso, y si espera I/O se queda parado desperdiciándolo. Un virtual thread es ligero, lo maneja la JVM y corre sobre un carrier (un platform thread); cuando bloquea en I/O se desmonta y libera el carrier para otro virtual. Así pocos hilos reales atienden millones de tareas. Sirven para I/O-bound; para CPU-bound no ayudan, y seguiría acotando la concurrencia hacia el downstream con un semáforo."

### Términos clave
`I/O-bound vs CPU-bound` · `platform/carrier thread` · `mount/unmount` · `pinning` · `ReentrantLock vs synchronized` · `backpressure hacia el downstream`
