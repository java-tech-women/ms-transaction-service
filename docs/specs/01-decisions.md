# System-transaction-service — Decisiones Técnicas

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |
| 1.1.0 | 2026-04-20 | Arquitecto / Líder Técnico | DEC-007: TransactionType encapsula operationType; DEC-008: C-REST-002 requiere query params |

---

## DEC-001: Ciclo de Vida de la Transacción (PENDING → COMPLETED / FAILED)

**Decisión:** La transacción se persiste en `transaction_db` con estado `PENDING` al inicio del flujo, antes de llamar a `product-service`. Se actualiza a `COMPLETED` o `FAILED` según el resultado de C-REST-003.

**Justificación:** Garantiza trazabilidad completa de cada intento, incluyendo los fallidos. Si el proceso muere entre pasos, existe un registro `PENDING` que puede ser investigado.

**Flujo:**
```
1. Recibe request → persiste Transaccion{status: PENDING, requestPayload}
2. Ejecuta chain de validación (C-REST-002)
3. Si validación falla → actualiza a FAILED, retorna error
4. Ejecuta Strategy → llama C-REST-003
5. Si C-REST-003 exitoso → actualiza a COMPLETED, guarda responsePayload, balanceBefore, balanceAfter
6. Emite C-EVENT-001 a Kafka
7. Si C-REST-003 falla → actualiza a FAILED, retorna error
```

---

## DEC-002: Almacenamiento de requestPayload y responsePayload

**Decisión:** Se persisten como columnas `JSONB` en la tabla `transactions`:
- `request_payload`: payload enviado a C-REST-003 (`{amount, operationType}`)
- `response_payload`: respuesta recibida de C-REST-003 (`{accountId, previousBalance, newBalance, operationType}`)

**Justificación:** Permite auditoría y diagnóstico sin depender de logs externos. Facilita la reconciliación de inconsistencias entre servicios.

---

## DEC-003: Circuit Breaker en C-REST-002 y C-REST-003

**Decisión:** Resilience4j Circuit Breaker aplicado a **ambas** llamadas REST hacia `product-service`. El fallback en ambos casos retorna `503 Service Unavailable`.

**Configuración:**

| Parámetro | C-REST-002 | C-REST-003 |
|-----------|-----------|-----------|
| `slidingWindowSize` | 10 | 10 |
| `failureRateThreshold` | 50% | 50% |
| `waitDurationInOpenState` | 30s | 30s |
| `permittedCallsInHalfOpenState` | 3 | 3 |
| Fallback | `ProductServiceUnavailableException` → 503 | `ProductServiceUnavailableException` → 503 |

**Justificación:** Si `product-service` está caído en la etapa de validación, no tiene sentido continuar. Si está caído en la actualización del saldo, la transacción se marca `FAILED`.

---

## DEC-004: Fallo de Kafka tras C-REST-003 Exitoso

**Decisión:** Si el saldo fue actualizado correctamente en `product-service` pero el publish a Kafka falla, se registra el error en el log y se retorna igualmente `201 Created` al cliente. El evento perdido se documenta como riesgo aceptado.

**Justificación:** Revertir el saldo en `product-service` requeriría una transacción distribuida (Saga/2PC), lo cual está fuera del alcance de este servicio en su versión actual. Ver **DT-001** y **RIESGO-001**.

**Implementación:** `try-catch` alrededor del publish Kafka; en el `catch` se loguea con nivel `ERROR` incluyendo el `transactionId`.

---

## DEC-005: SufficientBalanceRule Solo Aplica a RETIRO

**Decisión:** La regla `SufficientBalanceRule` en el Chain of Responsibility verifica el tipo de transacción antes de ejecutar la validación de saldo. Si `transactionType == CONSIGNACION`, pasa inmediatamente al siguiente eslabón sin validar.

**Justificación:** Una consignación siempre incrementa el saldo; no hay restricción de saldo mínimo en el origen.

---

## DEC-006: balanceBefore Obtenido de C-REST-002

**Decisión:** El valor `balanceBefore` de la transacción se toma del campo `currentBalance` de la respuesta de C-REST-002. No se realiza una llamada adicional para obtenerlo.

**Justificación:** C-REST-002 ya retorna el saldo actual como parte del contrato de validación. Reutilizar ese dato evita una llamada extra a `product-service`.

---

## DEC-009: AccountStatus como Enum de Dominio

**Decisión:** El estado de la cuenta se representa como el enum `AccountStatus` (`ACTIVE`, `INACTIVE`, `CANCELLED`) en lugar de `String`. `AccountValidationResponse` usa `AccountStatus status`, y `AccountActiveRule` compara con `AccountStatus.ACTIVE` sin valores literales.

**Justificación:** Elimina strings mágicos en la capa de dominio. El adaptador `ProductServiceClient` deserializa el valor JSON `"ACTIVE"` directamente al enum vía Jackson. Si el contrato de `product-service` cambia, solo se actualiza el enum.

---

## DEC-007: TransactionType Encapsula el Mapeo a OperationType

**Decisión:** El enum `TransactionType` tiene un campo `operationType` que encapsula la traducción al vocabulario del contrato de `product-service`:

| TransactionType | operationType |
|-----------------|---------------|
| `CONSIGNACION`  | `CREDIT`      |
| `RETIRO`        | `DEBIT`       |

**Uso:** `transactionType.getOperationType()` — los adaptadores llaman este método; no existe lógica condicional `if/switch` fuera del enum.

**Justificación:** Centraliza el mapeo en el dominio. Si se agrega un nuevo tipo de transacción, solo se actualiza el enum; los adaptadores no cambian.

---

## DEC-008: C-REST-002 Requiere operationType y amount como Query Params

**Decisión:** La llamada de validación a `product-service` (`GET /api/v1/products/{id}/validation`) incluye `operationType` y `amount` como query parameters, siguiendo el contrato del servicio:

```
GET /api/v1/products/{accountId}/validation?operationType=CREDIT&amount=200.00
```

**Justificación:** El contrato de `product-service` define estos parámetros como requeridos en la validación. El adaptador `ProductServiceClient` obtiene `operationType` vía `transactionType.getOperationType()` (ver DEC-007).

---

## DT-001 (Deuda Técnica): Ausencia de Transacción Distribuida

| Campo | Valor |
|-------|-------|
| ID | DT-001 |
| Tipo | Deuda Técnica Aceptada |
| Prioridad | Alta |
| Fecha de registro | 2026-04-20 |

**Descripción:** El flujo `actualizar saldo → publicar evento Kafka` no está protegido por ningún mecanismo de transacción distribuida. Si el saldo se actualiza pero el evento no se publica (o viceversa), el sistema queda en un estado inconsistente entre `product_db` y `movements_db`.

**Solución propuesta para producción:**
Implementar el patrón **Transactional Outbox**: guardar el evento Kafka pendiente en una tabla `outbox_events` dentro de la misma transacción de BD que persiste la `Transaccion`. Un proceso separado (poller o CDC con Debezium) publica los eventos de la outbox garantizando exactly-once delivery.

**Condición de activación:** Antes del paso a producción en entorno financiero real.

---

## RIESGO-001: Inconsistencia de Saldo por Fallo de Kafka

| Campo | Valor |
|-------|-------|
| ID | RIESGO-001 |
| Probabilidad | Baja |
| Impacto | Alto |

**Escenario:** C-REST-003 actualiza el saldo en `product_db`. Inmediatamente después, el broker Kafka no está disponible o el publish falla.

**Consecuencia:** El saldo en `product_db` está actualizado pero no existe registro del movimiento en `movements_db`. La transacción queda en `COMPLETED` en `transaction_db` pero sin evento Kafka correspondiente.

**Mitigaciones actuales:** Log de error con `transactionId` para reconciliación manual.
**Mitigación definitiva:** Implementar DT-001 (Transactional Outbox).

---

## RIESGO-002: product-service No Disponible

| Campo | Valor |
|-------|-------|
| ID | RIESGO-002 |
| Probabilidad | Baja |
| Impacto | Alto |

**Escenario:** `System-product-service` no responde durante C-REST-002 o C-REST-003.

**Consecuencia en C-REST-002:** No se puede validar la cuenta. La transacción se marca `FAILED` y retorna `503`. El cliente debe reintentar.

**Consecuencia en C-REST-003:** La validación fue exitosa pero el saldo no se actualizó. La transacción se marca `FAILED` y retorna `503`. **El saldo en `product-service` no se modifica** — no hay inconsistencia en este caso.

**Mitigaciones:** Circuit Breaker con `waitDurationInOpenState` de 30s + timeout explícito de 5s en `RestClient`.
