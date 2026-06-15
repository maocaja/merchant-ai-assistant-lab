# Ficha 07 — `ArrayList` vs `LinkedList`

**Bloque:** Java Core / Colecciones · **Anclado a:** `ParallelSettlementAnalyzer.buildAnswer()` (`new ArrayList<>()`)

**En una frase:** `ArrayList` = arreglo contiguo (rápido para acceso por índice); `LinkedList` = nodos doblemente enlazados (rápido para insertar/borrar *si ya estás en el nodo*). Ambos conservan orden de inserción.

### Comparación
| | `ArrayList` (arreglo) | `LinkedList` (nodos next/prev) |
|---|---|---|
| `get(i)` por índice | **O(1)** salto directo | **O(n)** camina nodo a nodo |
| add/remove al final | O(1) amortizado (a veces resize) | O(1) |
| add/remove en el medio | **O(n)** corre los elementos | O(1) **si ya estás en el nodo** (llegar es O(n)) |
| Memoria | compacta (solo el arreglo) | pesada (2 punteros + overhead por nodo) |
| Cache | **contigua → cache-friendly** | dispersa → **cache misses** |

### Errores comunes (que confundí al principio)
- `get(i)` rápido es de **`ArrayList`**, no de LinkedList (LinkedList camina los nodos).
- Borrar en `LinkedList` = **re-enlazar vecinos**, NO "re-indexar" (no tiene índices). El que "corre/re-indexa" elementos al borrar es **`ArrayList`**.

### Remate senior (lo que sorprende)
En la práctica **`ArrayList` casi siempre gana, incluso con muchas inserciones**, por **cache locality**: el arreglo contiguo se lee en bloques de caché; los nodos dispersos del LinkedList causan cache misses. El "O(1) de inserción" del LinkedList es **engañoso**: encontrar la posición primero es O(n). Hasta correr elementos en un ArrayList (copia de memoria en bloque) suele ganarle a recorrer un LinkedList.

**¿Cuándo LinkedList?** Casi nunca. Solo como cola/deque por los **extremos** — y aun así `ArrayDeque` suele ser mejor.

### ¿Cuándo en la vida real? La clase vs el concepto
- **La clase `java.util.LinkedList`:** casi nunca en código de app (gana `ArrayList`/`ArrayDeque`).
- **El concepto (nodos doblemente enlazados):** por todos lados, indirectamente.

**Escenario real #1 — LRU Cache** (HashMap + lista doblemente enlazada):
- HashMap → encuentra el nodo por key en O(1). Lista → mantiene orden de uso (frente = reciente, final = menos usado).
- `get`: el map da el nodo directo → muévelo al frente (O(1)). `put` lleno → elimina el del final (O(1)).
- **Por qué aquí SÍ:** su debilidad (caminar O(n) para hallar la posición) desaparece porque el HashMap entrega el nodo; queda solo su fortaleza (mover/borrar O(1)).
- En Java: `LinkedHashMap` (lista doblemente enlazada interna) con `accessOrder=true` + `removeEldestEntry` = LRU en pocas líneas.

**Estructuras de nodos enlazados que ya usas en producción:** `LinkedBlockingQueue` (cola dentro de los thread pools, ficha 01), `ConcurrentLinkedQueue`, `LinkedHashMap`, los bins de `ConcurrentHashMap` (ficha 05).

**Fintech:** Redis ≈ LRU cache distribuido. En el Merchant Assistant: LRU en memoria para datos calientes de un comercio o para cachear resultados de RAG.

### Frase de 30 segundos
> "`ArrayList` es un arreglo: `get(i)` O(1), borrar del medio O(n). `LinkedList` es doblemente enlazada: insertar/borrar O(1) si ya estás en el nodo, pero `get(i)` O(n). Uso `ArrayList` por defecto por cache locality; el O(1) del LinkedList engaña porque encontrar la posición es O(n) y hay cache misses. La clase casi no la uso, pero la estructura es clave en un LRU cache combinada con un HashMap, y la uso indirecto en `LinkedHashMap` y `LinkedBlockingQueue`."

### Términos clave
`arreglo contiguo vs nodos enlazados` · `O(1) vs O(n) acceso por índice` · `shift de elementos` · `doblemente enlazada` · `cache locality / cache miss` · `ArrayDeque`
