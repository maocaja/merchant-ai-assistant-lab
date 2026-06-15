# Ficha 05 — `ConcurrentHashMap`

**Bloque:** Concurrencia · **Anclado a:** `observability/InMemoryAgentTraceRepository.java`

**Concepto en una frase:** mapa thread-safe que bloquea **por bucket**, no el mapa entero — seguro bajo concurrencia y con alto throughput.

### El problema
`HashMap` **no es thread-safe**: dos hilos haciendo `put` a la vez (peor con *resize* interno) pueden **corromper la estructura, perder entradas** o (Java 7) colgar el proceso.

### Anclaje en mi código
`InMemoryAgentTraceRepository` guarda 1 traza por `/chat`. Tomcat atiende muchos requests en paralelo, cada uno en su hilo, **todos escribiendo al mismo mapa**:
```java
private final ConcurrentHashMap<String, AgentTrace> tracesByConversationId = new ConcurrentHashMap<>();
public void save(AgentTrace t) { tracesByConversationId.put(t.getConversationId(), t); }
```
Con un `HashMap` normal, requests simultáneos lo corromperían o perderían trazas.

### El "cómo" (nivel senior) — la diferencia es el candado
| Opción | Candado | Throughput |
|---|---|---|
| `Hashtable` / `synchronizedMap` | **uno global** para todo el mapa | malo: todos hacen fila |
| `ConcurrentHashMap` | **por bucket** (`synchronized` en el nodo + CAS para bins vacíos) | alto: buckets distintos = en paralelo |

Lecturas casi *lock-free*. Dos `conversationId` distintos → buckets distintos → no se estorban.

### Dos trampas de entrevista
1. **Operaciones compuestas NO son atómicas**, aunque uses CHM:
   ```java
   if (!map.containsKey(k)) map.put(k, v);   // ❌ race condition
   map.putIfAbsent(k, v);                     // ✅ atómico
   ```
   *Una* operación → atómica. *Combinar dos* → no, salvo `putIfAbsent`/`computeIfAbsent`/`compute`/`merge`.
2. **No admite `null`** (key ni value); `HashMap` sí. (En concurrencia `null` es ambiguo con "ausente".)

### Frase de 30 segundos
> "Uso ConcurrentHashMap en el repo de trazas porque Tomcat escribe desde muchos hilos a la vez. Hace cada `put`/`get` atómico y seguro, y bloquea por bucket en vez del mapa entero — por eso escala donde `synchronizedMap` se ahoga con un candado global. Eso sí, las operaciones compuestas como check-then-put no son atómicas: para eso uso `putIfAbsent`."

### Términos clave
`thread-safe` · `lock por bucket vs candado global` · `CAS` · `putIfAbsent/computeIfAbsent` · `operación compuesta = race condition` · `no admite null`
