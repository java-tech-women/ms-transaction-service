# System-transaction-service — Patrones GOF

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |
| 1.1.0 | 2026-04-20 | Arquitecto / Líder Técnico | TransactionType con campo operationType; ProductValidationPort firma actualizada con transactionType y amount |

---

## 1. Factory Method

### Propósito en el Dominio

Centralizar la creación de la entidad `Transaction`. `TransactionFactory` recibe el tipo de transacción y delega a un creator especializado que produce una `Transaction` en estado `PENDING` con los valores correctos según el tipo.

### Diagrama de Clases

```mermaid
classDiagram
    direction TB

    class TransactionFactory {
        +create(type: TransactionType, accountId: UUID, amount: BigDecimal) Transaction
        -creators: Map~TransactionType, TransactionCreator~
    }

    class TransactionCreator {
        <<interface>>
        +create(accountId: UUID, amount: BigDecimal) Transaction
    }

    class ConsignacionTransactionCreator {
        +create(accountId: UUID, amount: BigDecimal) Transaction
    }

    class RetiroTransactionCreator {
        +create(accountId: UUID, amount: BigDecimal) Transaction
    }

    class Transaction {
        +id: UUID
        +accountId: UUID
        +transactionType: TransactionType
        +amount: BigDecimal
        +balanceBefore: BigDecimal
        +balanceAfter: BigDecimal
        +status: TransactionStatus
        +requestPayload: String
        +responsePayload: String
        +timestamp: LocalDateTime
    }

    class TransactionType {
        <<enumeration>>
        CONSIGNACION
        RETIRO
        -operationType: String
        +getOperationType() String
    }

    class TransactionStatus {
        <<enumeration>>
        PENDING
        COMPLETED
        FAILED
    }

    TransactionFactory --> TransactionCreator : delega a
    TransactionFactory ..> TransactionType : recibe
    TransactionCreator <|.. ConsignacionTransactionCreator : implementa
    TransactionCreator <|.. RetiroTransactionCreator : implementa
    ConsignacionTransactionCreator ..> Transaction : crea
    RetiroTransactionCreator ..> Transaction : crea
    Transaction --> TransactionType
    Transaction --> TransactionStatus
```

### Estado Inicial por Creator

| Creator | `transactionType` | `status` inicial | `amount` | Demás campos |
|---------|-------------------|-----------------|----------|-------------|
| `ConsignacionTransactionCreator` | `CONSIGNACION` | `PENDING` | valor recibido | `balanceBefore`, `balanceAfter`, `requestPayload`, `responsePayload` = `null` |
| `RetiroTransactionCreator` | `RETIRO` | `PENDING` | valor recibido | idem |

### Lógica de Selección

```
TransactionFactory.create(type, accountId, amount):
    creator = creators.get(type)      // selección por tipo
    return creator.create(accountId, amount)
```

---

## 2. Strategy — Procesamiento de Transacción

### Propósito en el Dominio

Encapsular la lógica de comunicación con C-REST-003 según el tipo de operación. `CreateTransactionUseCaseImpl` no contiene `if/else` sobre `transactionType`; delega en la strategy correcta seleccionada en runtime.

### Diagrama de Clases

```mermaid
classDiagram
    direction TB

    class ProcessTransactionStrategy {
        <<interface>>
        +execute(transaction: Transaction, validationResponse: AccountValidationResponse) UpdateBalanceResponse
        +supports(type: TransactionType) boolean
    }

    class ConsignacionStrategy {
        -productBalancePort: ProductBalancePort
        +execute(transaction, validationResponse) UpdateBalanceResponse
        +supports(type) boolean
    }

    class RetiroStrategy {
        -productBalancePort: ProductBalancePort
        +execute(transaction, validationResponse) UpdateBalanceResponse
        +supports(type) boolean
    }

    class CreateTransactionUseCaseImpl {
        -strategies: List~ProcessTransactionStrategy~
        +ejecutar(request: CreateTransactionRequest) Transaction
        -selectStrategy(type: TransactionType) ProcessTransactionStrategy
    }

    class ProductBalancePort {
        <<interface>>
        +updateBalance(accountId: UUID, request: UpdateBalanceRequest) UpdateBalanceResponse
    }

    class UpdateBalanceRequest {
        +amount: BigDecimal
        +operationType: String
    }

    ProcessTransactionStrategy <|.. ConsignacionStrategy : implementa
    ProcessTransactionStrategy <|.. RetiroStrategy : implementa
    CreateTransactionUseCaseImpl --> ProcessTransactionStrategy : selecciona y ejecuta
    ConsignacionStrategy --> ProductBalancePort : operationType=CREDIT
    RetiroStrategy --> ProductBalancePort : operationType=DEBIT
    ConsignacionStrategy ..> UpdateBalanceRequest : crea
    RetiroStrategy ..> UpdateBalanceRequest : crea
```

### Descripción de Cada Strategy

| Strategy | `supports()` | `execute()` — lógica | `operationType` enviado |
|----------|-------------|---------------------|------------------------|
| `ConsignacionStrategy` | `type == CONSIGNACION` | Llama `ProductBalancePort.updateBalance()` con `CREDIT` | `CREDIT` |
| `RetiroStrategy` | `type == RETIRO` | Llama `ProductBalancePort.updateBalance()` con `DEBIT` | `DEBIT` |

### Cómo se Selecciona la Strategy Correcta

```
CreateTransactionUseCaseImpl.selectStrategy(type):
    return strategies
        .stream()
        .filter(s -> s.supports(type))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("No strategy for: " + type))
```

Las strategies son inyectadas como `List<ProcessTransactionStrategy>` por Spring. Cada una está anotada con `@Component`.

---

## 3. Chain of Responsibility — Validación de Cuenta

### Propósito en el Dominio

Validar secuencialmente que la cuenta cumple todas las precondiciones antes de procesar la transacción. Cada regla es independiente: decide si pasa al siguiente eslabón o interrumpe la cadena lanzando una excepción de negocio.

### Diagrama de Clases

```mermaid
classDiagram
    direction TB

    class TransactionBusinessRule {
        <<abstract>>
        -next: TransactionBusinessRule
        +setNext(rule: TransactionBusinessRule) TransactionBusinessRule
        +validate(request: CreateTransactionRequest, context: ValidationContext) void
        #passToNext(request, context) void
    }

    class AccountExistsRule {
        -productValidationPort: ProductValidationPort
        +validate(request, context) void
    }

    class AccountActiveRule {
        +validate(request, context) void
    }

    class SufficientBalanceRule {
        +validate(request, context) void
    }

    class ValidationContext {
        +accountValidationResponse: AccountValidationResponse
    }

    class AccountValidationResponse {
        +accountId: UUID
        +status: AccountStatus
        +currentBalance: BigDecimal
        +accountType: String
    }

    class AccountStatus {
        <<enumeration>>
        ACTIVE
        INACTIVE
        CANCELLED
    }

    class ProductValidationPort {
        <<interface>>
        +validate(accountId: UUID, transactionType: TransactionType, amount: BigDecimal) AccountValidationResponse
    }

    TransactionBusinessRule <|-- AccountExistsRule : extiende
    TransactionBusinessRule <|-- AccountActiveRule : extiende
    TransactionBusinessRule <|-- SufficientBalanceRule : extiende
    AccountExistsRule --> AccountActiveRule : next
    AccountActiveRule --> SufficientBalanceRule : next
    SufficientBalanceRule --> TransactionBusinessRule : next = null
    AccountExistsRule --> ProductValidationPort : invoca C-REST-002
    AccountExistsRule --> ValidationContext : popula
    AccountActiveRule --> ValidationContext : lee
    SufficientBalanceRule --> ValidationContext : lee
```

### Descripción de Cada Regla

| Regla | Qué valida | Excepción si falla | HTTP |
|-------|-----------|-------------------|------|
| `AccountExistsRule` | Invoca C-REST-002. Si retorna 404 o product-service no responde, corta la cadena. Guarda respuesta en `ValidationContext` | `AccountNotFoundException` | 404 |
| `AccountActiveRule` | `context.accountValidationResponse.status == AccountStatus.ACTIVE` | `AccountInactiveException` | 422 |
| `SufficientBalanceRule` | Solo si `transactionType == RETIRO`: `context.currentBalance >= request.amount` | `InsufficientBalanceException` | 422 |

### Flujo de Ejecución del Chain

```
CreateTransactionUseCaseImpl:

    [1] Persiste Transaction{status: PENDING}

    [2] AccountExistsRule.validate(request, context)
        → Llama ProductValidationPort.validate(accountId)     [C-REST-002]
        → Si 404 o 503: lanza AccountNotFoundException        ✗ CORTA → FAILED
        → Si OK: guarda respuesta en ValidationContext
                 (status, currentBalance, accountType)
        → Llama passToNext()

    [3] AccountActiveRule.validate(request, context)
        → Si context.status != "ACTIVA": lanza AccountInactiveException  ✗ CORTA → FAILED
        → Si OK: llama passToNext()

    [4] SufficientBalanceRule.validate(request, context)
        → Si transactionType == CONSIGNACION: pasa directamente  ✓
        → Si transactionType == RETIRO:
            Si context.currentBalance < request.amount:
                lanza InsufficientBalanceException             ✗ CORTA → FAILED
            Si OK: next == null → cadena completada            ✓

    [5] (chain completada)
        transaction.setBalanceBefore(context.currentBalance)

    [6] selectStrategy(transactionType).execute(transaction, context)
        → Llama ProductBalancePort.updateBalance()             [C-REST-003]
        → Si falla (503): transaction.setStatus(FAILED)        ✗ → FAILED
        → Si OK: transaction.setStatus(COMPLETED)
                 transaction.setBalanceAfter(response.newBalance)
                 transaction.setRequestPayload(...)
                 transaction.setResponsePayload(...)           ✓

    [7] Persiste Transaction{status: COMPLETED/FAILED}

    [8] Si COMPLETED: TransactionEventPort.publish(C-EVENT-001)
        → Si Kafka falla: log ERROR (ver DEC-004)
```

### Construcción de la Cadena

La cadena se construye en `CreateTransactionUseCaseImpl` al momento de la inyección:

```java
accountExistsRule
    .setNext(accountActiveRule)
    .setNext(sufficientBalanceRule);
```
