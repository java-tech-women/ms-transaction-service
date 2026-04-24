# System-transaction-service — Modelo de Dominio

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |

---

## Entidades y Value Objects

### Entidad Principal: `Transaction`

Raíz del agregado. Representa una operación financiera (consignación o retiro) procesada sobre una cuenta.

| Atributo | Tipo Java | Tipo BD | Nullable | Descripción |
|----------|-----------|---------|----------|-------------|
| `id` | `UUID` | `UUID` | No | PK, autogenerado |
| `accountId` | `UUID` | `UUID` | No | Cuenta sobre la que opera |
| `transactionType` | `TransactionType` | `VARCHAR(20)` | No | `CONSIGNACION` o `RETIRO` |
| `amount` | `BigDecimal` | `NUMERIC(19,2)` | No | Monto de la operación. Siempre `> 0` |
| `balanceBefore` | `BigDecimal` | `NUMERIC(19,2)` | Sí | Saldo antes de la operación. Obtenido de C-REST-002. `null` si falla antes de validar |
| `balanceAfter` | `BigDecimal` | `NUMERIC(19,2)` | Sí | Saldo después de la operación. Obtenido de C-REST-003. `null` si la transacción falla |
| `status` | `TransactionStatus` | `VARCHAR(20)` | No | Estado del ciclo de vida |
| `requestPayload` | `String` | `JSONB` | Sí | JSON enviado a C-REST-003 |
| `responsePayload` | `String` | `JSONB` | Sí | JSON recibido de C-REST-003 |
| `timestamp` | `LocalDateTime` | `TIMESTAMPTZ` | No | Fecha y hora UTC de creación. Autogenerado |

### Enums del Dominio

**`TransactionType`**
| Valor | Descripción | Operación en product-service |
|-------|-------------|------------------------------|
| `CONSIGNACION` | Depósito de dinero en la cuenta | `CREDIT`: `saldo += amount` |
| `RETIRO` | Extracción de dinero de la cuenta | `DEBIT`: `saldo -= amount` |

**`TransactionStatus`**
| Valor | Descripción |
|-------|-------------|
| `PENDING` | Transacción iniciada, aún no procesada |
| `COMPLETED` | Saldo actualizado exitosamente en product-service |
| `FAILED` | La transacción no pudo completarse (validación fallida o error en product-service) |

---

## Reglas de Negocio

| ID | Regla | Capa de implementación |
|----|-------|------------------------|
| RN-001 | `amount` debe ser estrictamente positivo (`> 0`) | Validación declarativa OpenAPI + `CreateTransactionUseCase` |
| RN-002 | `CONSIGNACION`: requiere que la cuenta exista y esté en estado `ACTIVA` | `AccountExistsRule` + `AccountActiveRule` |
| RN-003 | `RETIRO`: requiere cuenta `ACTIVA` y `currentBalance >= amount` | `AccountExistsRule` + `AccountActiveRule` + `SufficientBalanceRule` |
| RN-004 | Toda transacción inicia con estado `PENDING` | `TransactionFactory` |
| RN-005 | Una transacción pasa a `COMPLETED` solo si C-REST-003 retorna 200 | `CreateTransactionUseCase` |
| RN-006 | Una transacción pasa a `FAILED` si la validación falla o C-REST-003 falla | `CreateTransactionUseCase` |
| RN-007 | `balanceBefore` se obtiene del campo `currentBalance` de la respuesta de C-REST-002 | `AccountExistsRule` |
| RN-008 | `balanceAfter` se obtiene del campo `newBalance` de la respuesta de C-REST-003 | `CreateTransactionUseCase` |
| RN-009 | El evento Kafka `C-EVENT-001` solo se publica si `status == COMPLETED` | `CreateTransactionUseCase` |
| RN-010 | `requestPayload` y `responsePayload` se persisten para trazabilidad de la integración | `CreateTransactionUseCase` |
| RN-011 | `SufficientBalanceRule` se evalúa únicamente para transacciones de tipo `RETIRO` | `SufficientBalanceRule` |

---

## Máquina de Estados de la Transacción

```mermaid
stateDiagram-v2
    direction LR

    [*] --> PENDING : Transacción recibida\nPersistida en transaction_db

    PENDING --> COMPLETED : C-REST-003 exitoso\nSaldo actualizado en product-service\nEvento Kafka publicado

    PENDING --> FAILED : Validación fallida\n(cuenta no existe, inactiva,\nsaldo insuficiente)\no C-REST-003 fallido\no product-service no disponible

    COMPLETED --> [*] : Estado final
    FAILED --> [*] : Estado final

    note right of PENDING
        balanceBefore disponible
        si C-REST-002 fue exitoso
    end note

    note right of COMPLETED
        balanceBefore y balanceAfter
        requestPayload y responsePayload
        almacenados
    end note
```

---

## Schema de la Tabla `transactions`

```sql
-- Liquibase changelog: V1__create_transactions_table.sql

CREATE TABLE transactions (
    id                  UUID            NOT NULL DEFAULT gen_random_uuid(),
    account_id          UUID            NOT NULL,
    transaction_type    VARCHAR(20)     NOT NULL,
    amount              NUMERIC(19, 2)  NOT NULL,
    balance_before      NUMERIC(19, 2)  NULL,
    balance_after       NUMERIC(19, 2)  NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    request_payload     JSONB           NULL,
    response_payload    JSONB           NULL,
    timestamp           TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_transactions
        PRIMARY KEY (id),

    CONSTRAINT chk_transactions_amount_positive
        CHECK (amount > 0),

    CONSTRAINT chk_transactions_type
        CHECK (transaction_type IN ('CONSIGNACION', 'RETIRO')),

    CONSTRAINT chk_transactions_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),

    CONSTRAINT chk_transactions_balance_before_non_negative
        CHECK (balance_before IS NULL OR balance_before >= 0),

    CONSTRAINT chk_transactions_balance_after_non_negative
        CHECK (balance_after IS NULL OR balance_after >= 0)
);

-- Índices
CREATE INDEX idx_transactions_account_id
    ON transactions (account_id);

CREATE INDEX idx_transactions_status
    ON transactions (status);

CREATE INDEX idx_transactions_timestamp
    ON transactions (timestamp DESC);

-- Rollback
-- DROP TABLE IF EXISTS transactions;
```

### Justificación de Decisiones de Schema

| Decisión | Justificación |
|----------|---------------|
| `JSONB` para `request_payload` y `response_payload` | Permite consultas sobre el contenido del JSON si se requiere diagnóstico. Más eficiente que `TEXT` para búsquedas |
| `balance_before` y `balance_after` nullable | Son `null` en transacciones `FAILED` que no llegaron a ejecutar la integración |
| `NUMERIC(19,2)` para montos | Precisión decimal exacta. `FLOAT`/`DOUBLE` prohibidos en contextos financieros |
| `TIMESTAMPTZ` para `timestamp` | Almacena zona horaria para correlación de eventos en sistemas distribuidos |
| Sin FK a `accounts` | `account_id` es referencia lógica entre bounded contexts distintos |
| `CHECK amount > 0` | Segunda línea de defensa después de la validación en capa de aplicación |
