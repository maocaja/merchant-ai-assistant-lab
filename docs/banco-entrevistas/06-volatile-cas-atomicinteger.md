# Ficha 06 — `volatile`, CAS y `AtomicInteger` (concurrencia optimista sin candado)

**Bloque:** Concurrencia · **Conecta con:** [ficha 05 ConcurrentHashMap](05-concurrenthashmap.md) · Optimistic Locking del ERP (mismo concepto, en BD)

### Pesimista vs Optimista
- **Pesimista:** asume conflicto → **bloquea ANTES** (candado). Nadie entra hasta soltar. (`synchronized`, pessimistic locking.)
- **Optimista:** asume que el conflicto es **raro** → **no bloquea**, intenta y verifica; si alguien ganó, **reintenta**. (CAS, optimistic locking.)

### CAS (Compare-And-Swap) — el motor
Instrucción atómica del CPU: *"si el valor actual es el que esperaba, cámbialo por el nuevo; si no, falla (devuelve `false`) y reintento"*. **No lanza excepción, no bloquea.**
Ciclo: leer actual → calcular nuevo → `CAS(espero=actual, pongo=nuevo)` → si cambió, **re-leo el valor nuevo y reintento**.

**Analogía (Google Doc):** abres en v5, editas, Guardar → el sistema compara "¿sigue en v5?": sí → guarda v6; no (ya es v6) → rechaza, recargas, reaplicas, reintentas. Nunca bloqueaste el doc.
**Conexión real:** el Optimistic Locking del ERP (campo `version`) es **CAS en base de datos**: "actualiza solo si la versión sigue igual".

### `volatile` — VISIBILIDAD (no atomicidad)
Cada core tiene su caché (cuaderno personal). Sin `volatile`, un hilo lee su copia vieja y no ve cambios de otros. Con `volatile`: no hay copias locales → todos leen/escriben en memoria principal (pizarra central) → todos ven el último valor.
⚠️ **Trampa:** `volatile` da visibilidad pero **NO atomicidad**. `contador++` sobre `volatile` sigue inseguro (`++` = leer+sumar+escribir, 3 pasos).

### `AtomicInteger` — `++` atómico sin candado
`contador++` no es atómico → dos hilos leen 5, ambos escriben 6 → se pierde un incremento.
`AtomicInteger.incrementAndGet()` usa **CAS** por dentro: lee 5 → CAS(espero 5, pongo 6); si falló (ya era 6) → relee y reintenta 7. Atómico, **sin candado**. (Su valor interno es `volatile`.)

### El cuadro que une todo
| Herramienta | Da | Cómo |
|---|---|---|
| `volatile` | visibilidad | sin cachés locales; memoria principal |
| CAS | atomicidad optimista | compara-y-cambia, reintenta |
| `AtomicInteger` | `++` atómico sin candado | valor `volatile` + CAS |
| `ConcurrentHashMap` | mapa seguro y rápido | lecturas `volatile` + CAS (bin vacío) + lock por bucket |

### Frase de 30 segundos
> "CAS es concurrencia optimista: en vez de bloquear, lee el valor, y al escribir compara que no haya cambiado; si alguien ganó, no lanza excepción ni espera — re-lee y reintenta. `AtomicInteger` lo usa para incrementar sin candado. `volatile` es distinto: solo garantiza visibilidad —que todos vean el último valor— pero no atomicidad, por eso `contador++` con `volatile` sigue siendo inseguro."

### Términos clave
`optimista vs pesimista` · `CAS` · `compare-and-swap` · `non-blocking / lock-free` · `visibilidad vs atomicidad` · `volatile` · `AtomicInteger` · `optimistic locking = CAS en BD`
