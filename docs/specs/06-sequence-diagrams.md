# System-transaction-service — Diagramas de Secuencia

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |
| 1.1.0 | 2026-04-20 | Arquitecto / Líder Técnico | C-REST-002 actualizado con query params operationType y amount |

---

## SD-001: CONSIGNACION — Happy Path

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant GW as API Gateway
    participant TC as TransactionController
    participant CTU as CreateTransactionUseCase
    participant Repo as TransactionRepositoryPort
    participant Chain as ValidationChain
    participant PSC as ProductServiceClient
    participant PS as product-service
    participant Strategy as ConsignacionStrategy
    participant Kafka as Apache Kafka
    participant DB as transaction_db

    Client->>GW: POST /api/v1/transactions\n{accountId, transactionType: CONSIGNACION, amount: 200.00}\nBearer JWT
    GW->>TC: POST /api/v1/transactions (JWT validado)
    TC->>TC: @Valid — valida formato del request
    TC->>CTU: ejecutar(CreateTransactionRequest)

    Note over CTU,DB: 1. Persistir PENDING
    CTU->>Repo: save(Transaction{status: PENDING})
    Repo->>DB: INSERT INTO transactions (..., status='PENDING')
    DB-->>Repo: Transaction guardada
    Repo-->>CTU: Transaction{id: uuid, status: PENDING}

    Note over CTU,Chain: 2. Chain of Responsibility
    CTU->>Chain: AccountExistsRule.validate(accountId)
    Chain->>PSC: validate(accountId)
    PSC->>PS: GET /api/v1/products/{accountId}/validation?operationType=CREDIT&amount=200.00 [C-REST-002]\nBearer JWT
    PS-->>PSC: 200 OK {accountId, status: ACTIVA, currentBalance: 500.00, accountType: CUENTA_AHORROS}
    PSC-->>Chain: AccountValidationResponse (guardado en ValidationContext)

    Chain->>Chain: AccountActiveRule.validate()\n[status == ACTIVA ✓]
    Chain->>Chain: SufficientBalanceRule.validate()\n[CONSIGNACION → pasa directamente ✓]
    CTU->>CTU: transaction.setBalanceBefore(500.00)

    Note over CTU,Strategy: 3. Strategy — ConsignacionStrategy
    CTU->>Strategy: execute(transaction, context)
    Strategy->>PSC: updateBalance(accountId, {amount: 200.00, operationType: CREDIT})
    PSC->>PS: POST /api/v1/products/{accountId}/balance [C-REST-003]\n{amount: 200.00, operationType: CREDIT}
    PS-->>PSC: 200 OK {accountId, previousBalance: 500.00, newBalance: 700.00, operationType: CREDIT}
    PSC-->>Strategy: UpdateBalanceResponse

    Strategy-->>CTU: UpdateBalanceResponse{newBalance: 700.00}

    Note over CTU,DB: 4. Actualizar a COMPLETED
    CTU->>CTU: transaction.setStatus(COMPLETED)\ntransaction.setBalanceAfter(700.00)\ntransaction.setRequestPayload(...)\ntransaction.setResponsePayload(...)
    CTU->>Repo: save(Transaction{status: COMPLETED})
    Repo->>DB: UPDATE transactions SET status='COMPLETED', balance_after=700.00, ...
    DB-->>Repo: actualizado
    Repo-->>CTU: Transaction{status: COMPLETED}

    Note over CTU,Kafka: 5. Publicar C-EVENT-001
    CTU->>Kafka: publish("transaction.completed",\n{transactionId, accountId, transactionType: CONSIGNACION,\namount: 200.00, balanceAfter: 700.00, timestamp})
    Kafka-->>CTU: ACK

    CTU-->>TC: Transaction{status: COMPLETED}
    TC-->>GW: 201 Created\n{id, accountId, transactionType: CONSIGNACION,\namount: 200.00, balanceBefore: 500.00,\nbalanceAfter: 700.00, status: COMPLETED, timestamp}
    GW-->>Client: 201 Created
```

---

## SD-002: RETIRO — Happy Path

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant TC as TransactionController
    participant CTU as CreateTransactionUseCase
    participant Repo as TransactionRepositoryPort
    participant Chain as ValidationChain
    participant PSC as ProductServiceClient
    participant PS as product-service
    participant Strategy as RetiroStrategy
    participant Kafka as Apache Kafka
    participant DB as transaction_db

    Client->>TC: POST /api/v1/transactions\n{accountId, transactionType: RETIRO, amount: 150.00}\nBearer JWT
    TC->>CTU: ejecutar(CreateTransactionRequest)

    CTU->>Repo: save(Transaction{status: PENDING})
    Repo->>DB: INSERT ... status='PENDING'
    DB-->>CTU: Transaction{status: PENDING}

    CTU->>Chain: AccountExistsRule.validate(accountId)
    Chain->>PSC: validate(accountId)
    PSC->>PS: GET /api/v1/products/{accountId}/validation?operationType=DEBIT&amount=150.00 [C-REST-002]
    PS-->>PSC: 200 OK {status: ACTIVA, currentBalance: 500.00}
    PSC-->>Chain: ValidationContext{currentBalance: 500.00}

    Chain->>Chain: AccountActiveRule\n[ACTIVA ✓]
    Chain->>Chain: SufficientBalanceRule\n[RETIRO: 500.00 >= 150.00 ✓]
    CTU->>CTU: transaction.setBalanceBefore(500.00)

    CTU->>Strategy: execute(transaction, context)
    Strategy->>PSC: updateBalance(accountId, {amount: 150.00, operationType: DEBIT})
    PSC->>PS: POST /api/v1/products/{accountId}/balance [C-REST-003]\n{amount: 150.00, operationType: DEBIT}
    PS-->>PSC: 200 OK {previousBalance: 500.00, newBalance: 350.00}
    PSC-->>CTU: UpdateBalanceResponse{newBalance: 350.00}

    CTU->>CTU: transaction.setStatus(COMPLETED)\ntransaction.setBalanceAfter(350.00)
    CTU->>Repo: save(Transaction{status: COMPLETED})
    Repo->>DB: UPDATE transactions SET status='COMPLETED', balance_after=350.00
    DB-->>CTU: actualizado

    CTU->>Kafka: publish("transaction.completed",\n{transactionId, RETIRO, amount: 150.00, balanceAfter: 350.00})
    Kafka-->>CTU: ACK

    CTU-->>TC: Transaction{status: COMPLETED}
    TC-->>Client: 201 Created {id, status: COMPLETED, balanceBefore: 500.00, balanceAfter: 350.00, ...}
```

---

## SD-003: Cuenta No Existe — Error 404

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant TC as TransactionController
    participant CTU as CreateTransactionUseCase
    participant Repo as TransactionRepositoryPort
    participant Chain as ValidationChain
    participant PSC as ProductServiceClient
    participant PS as product-service
    participant EH as GlobalExceptionHandler
    participant DB as transaction_db

    Client->>TC: POST /api/v1/transactions\n{accountId: UUID-inexistente, transactionType: CONSIGNACION, amount: 100.00}
    TC->>CTU: ejecutar(CreateTransactionRequest)

    CTU->>Repo: save(Transaction{status: PENDING})
    Repo->>DB: INSERT ... status='PENDING'

    CTU->>Chain: AccountExistsRule.validate(accountId)
    Chain->>PSC: validate(accountId)
    PSC->>PS: GET /api/v1/products/{accountId}/validation?operationType=CREDIT&amount=100.00 [C-REST-002]
    PS-->>PSC: 404 Not Found

    PSC-->>Chain: AccountNotFoundException lanzada
    Chain-->>CTU: AccountNotFoundException propagada

    CTU->>CTU: transaction.setStatus(FAILED)
    CTU->>Repo: save(Transaction{status: FAILED})
    Repo->>DB: UPDATE transactions SET status='FAILED'

    CTU-->>TC: AccountNotFoundException propagada
    TC-->>EH: AccountNotFoundException

    EH-->>Client: 404 Not Found\n{\n  "timestamp": "2026-04-20T...",\n  "status": 404,\n  "error": "Not Found",\n  "message": "Cuenta no encontrada con id: UUID-inexistente",\n  "path": "/api/v1/transactions"\n}

    Note over Chain: La cadena se interrumpe en la primera regla.\nNo se llama a C-REST-003.\nNo se emite evento Kafka.
```

---

## SD-004: Cuenta Inactiva — Error 422

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant TC as TransactionController
    participant CTU as CreateTransactionUseCase
    participant Repo as TransactionRepositoryPort
    participant Chain as ValidationChain
    participant PSC as ProductServiceClient
    participant PS as product-service
    participant EH as GlobalExceptionHandler
    participant DB as transaction_db

    Client->>TC: POST /api/v1/transactions\n{accountId, transactionType: RETIRO, amount: 100.00}
    TC->>CTU: ejecutar(CreateTransactionRequest)

    CTU->>Repo: save(Transaction{status: PENDING})
    Repo->>DB: INSERT ... status='PENDING'

    CTU->>Chain: AccountExistsRule.validate(accountId)
    Chain->>PSC: validate(accountId)
    PSC->>PS: GET /api/v1/products/{accountId}/validation?operationType=DEBIT&amount=100.00 [C-REST-002]
    PS-->>PSC: 200 OK {status: INACTIVA, currentBalance: 300.00}
    PSC-->>Chain: ValidationContext{status: INACTIVA}

    Chain->>Chain: AccountActiveRule.validate()\n[status == INACTIVA ≠ ACTIVA ✗]
    Chain-->>CTU: AccountInactiveException lanzada

    CTU->>CTU: transaction.setStatus(FAILED)
    CTU->>Repo: save(Transaction{status: FAILED})
    Repo->>DB: UPDATE transactions SET status='FAILED'

    CTU-->>TC: AccountInactiveException propagada
    TC-->>EH: AccountInactiveException

    EH-->>Client: 422 Unprocessable Entity\n{\n  "timestamp": "2026-04-20T...",\n  "status": 422,\n  "error": "Unprocessable Entity",\n  "message": "La cuenta no está activa. Estado actual: INACTIVA",\n  "path": "/api/v1/transactions"\n}
```

---

## SD-005: RETIRO con Saldo Insuficiente — Error 422

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant TC as TransactionController
    participant CTU as CreateTransactionUseCase
    participant Repo as TransactionRepositoryPort
    participant Chain as ValidationChain
    participant PSC as ProductServiceClient
    participant PS as product-service
    participant EH as GlobalExceptionHandler
    participant DB as transaction_db

    Client->>TC: POST /api/v1/transactions\n{accountId, transactionType: RETIRO, amount: 800.00}
    TC->>CTU: ejecutar(CreateTransactionRequest)

    CTU->>Repo: save(Transaction{status: PENDING})

    CTU->>Chain: AccountExistsRule.validate(accountId)
    Chain->>PSC: validate(accountId)
    PSC->>PS: GET /api/v1/products/{accountId}/validation?operationType=DEBIT&amount=800.00 [C-REST-002]
    PS-->>PSC: 200 OK {status: ACTIVA, currentBalance: 300.00}
    PSC-->>Chain: ValidationContext{status: ACTIVA, currentBalance: 300.00}

    Chain->>Chain: AccountActiveRule.validate()\n[ACTIVA ✓]
    Chain->>Chain: SufficientBalanceRule.validate()\n[RETIRO: 300.00 < 800.00 ✗]
    Chain-->>CTU: InsufficientBalanceException lanzada

    CTU->>CTU: transaction.setStatus(FAILED)
    CTU->>Repo: save(Transaction{status: FAILED})
    Repo->>DB: UPDATE transactions SET status='FAILED'

    CTU-->>TC: InsufficientBalanceException propagada
    TC-->>EH: InsufficientBalanceException

    EH-->>Client: 422 Unprocessable Entity\n{\n  "timestamp": "2026-04-20T...",\n  "status": 422,\n  "error": "Unprocessable Entity",\n  "message": "Saldo insuficiente. Saldo disponible: $300.00. Monto solicitado: $800.00",\n  "path": "/api/v1/transactions"\n}

    Note over Chain: C-REST-003 nunca se invoca.\nEl saldo en product-service no se modifica.\nNo hay inconsistencia entre servicios.
```

---

## SD-006: product-service No Disponible — Error 503

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant TC as TransactionController
    participant CTU as CreateTransactionUseCase
    participant Repo as TransactionRepositoryPort
    participant Chain as ValidationChain
    participant PSC as ProductServiceClient
    participant CB as Circuit Breaker
    participant EH as GlobalExceptionHandler
    participant DB as transaction_db

    Client->>TC: POST /api/v1/transactions\n{accountId, transactionType: CONSIGNACION, amount: 100.00}
    TC->>CTU: ejecutar(CreateTransactionRequest)

    CTU->>Repo: save(Transaction{status: PENDING})

    CTU->>Chain: AccountExistsRule.validate(accountId)
    Chain->>PSC: validate(accountId)
    PSC->>CB: Circuit Breaker — verifica estado

    alt Circuit Breaker ABIERTO (product-service caído)
        CB-->>PSC: CallNotPermittedException (circuito abierto)
        PSC-->>Chain: ProductServiceUnavailableException
    else product-service no responde (timeout)
        PSC->>PSC: GET /api/v1/products/{accountId}/validation\n[Timeout 5s — sin respuesta]
        PSC-->>Chain: ProductServiceUnavailableException
        Note over CB: Circuit Breaker registra fallo.\nTras umbral (50%) → ABIERTO
    end

    Chain-->>CTU: ProductServiceUnavailableException propagada

    CTU->>CTU: transaction.setStatus(FAILED)
    CTU->>Repo: save(Transaction{status: FAILED})
    Repo->>DB: UPDATE transactions SET status='FAILED'

    CTU-->>TC: ProductServiceUnavailableException propagada
    TC-->>EH: ProductServiceUnavailableException

    EH-->>Client: 503 Service Unavailable\n{\n  "timestamp": "2026-04-20T...",\n  "status": 503,\n  "error": "Service Unavailable",\n  "message": "El servicio de productos no está disponible. Intente nuevamente más tarde.",\n  "path": "/api/v1/transactions"\n}

    Note over PSC,CB: Aplica igualmente si product-service\nno responde durante C-REST-003.\nEn ese caso el saldo NO fue modificado\n→ no hay inconsistencia.
```

---

## SD-007: GET /api/v1/transactions?accountId={id}

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant TC as TransactionController
    participant GTU as GetTransactionsByAccountUseCase
    participant Repo as TransactionRepositoryPort
    participant DB as transaction_db
    participant EH as GlobalExceptionHandler

    Client->>TC: GET /api/v1/transactions?accountId={uuid}\nBearer JWT
    TC->>TC: Valida formato UUID del query param
    TC->>GTU: ejecutar(accountId)

    GTU->>Repo: findByAccountId(accountId)
    Repo->>DB: SELECT * FROM transactions\nWHERE account_id = ?\nORDER BY timestamp DESC
    DB-->>Repo: Lista de transacciones

    alt Lista con resultados
        Repo-->>GTU: List~Transaction~ (N elementos)
        GTU-->>TC: List~TransactionResponse~
        TC-->>Client: 200 OK\n[\n  {id, accountId, transactionType, amount,\n   balanceBefore, balanceAfter, status, timestamp},\n  ...\n]
    else Lista vacía (cuenta sin transacciones)
        Repo-->>GTU: List~Transaction~ (vacía)
        GTU-->>TC: List~TransactionResponse~ (vacía)
        TC-->>Client: 200 OK\n[]
    end

    Note over GTU: No se valida si la cuenta existe.\nSi accountId no tiene transacciones\nse retorna lista vacía (200), no 404.
```
