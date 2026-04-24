# System-transaction-service — Diagrama C4 Level 3 (Componentes)

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |
| 1.1.0 | 2026-04-20 | Arquitecto / Líder Técnico | C-REST-002 recibe operationType y amount como query params; TransactionType encapsula mapeo a operationType |

Diagrama en **Structurizr DSL**. Nivel 3 = componentes internos del contenedor `System-transaction-service`.

---

## DSL Structurizr

```dsl
workspace "System-transaction-service — C4 Level 3" "Componentes internos del microservicio de transacciones financieras" {

  model {

    # Actores y sistemas externos
    clientApp      = softwareSystem "Cliente (Web / Mobile)" "Origina la solicitud de consignación o retiro." "External System"
    productService = softwareSystem "System-product-service" "Valida cuentas (C-REST-002) y actualiza saldo (C-REST-003)." "External System"
    kafkaBroker    = softwareSystem "Apache Kafka" "Broker de mensajería. Topic: transaction.completed" "External System"
    keycloak       = softwareSystem "Keycloak" "Proveedor de identidad. Emite y firma tokens JWT RS256." "External System"
    apiGateway     = softwareSystem "System-api-gateway" "Punto de entrada unificado. Puerto 8084." "External System"

    transactionSystem = softwareSystem "System-transaction-service" "Orquesta el flujo transaccional: validar cuenta, actualizar saldo, emitir evento." {

      transactionDB = container "transaction_db" "Base de datos exclusiva del servicio de transacciones." "PostgreSQL 15" "Database"

      transactionApp = container "System-transaction-service" "Microservicio Spring Boot que procesa consignaciones y retiros." "Java 17 / Spring Boot 3" {

        # ── Adaptador de Entrada ──────────────────────────────────────────────
        restController = component "TransactionController" \
          "Adaptador REST de entrada. Expone POST /api/v1/transactions y GET /api/v1/transactions?accountId. Valida formato con @Valid y delega a los casos de uso." \
          "Spring @RestController — infrastructure/adapter/in/rest/"

        # ── Casos de Uso ─────────────────────────────────────────────────────
        createTransactionUC = component "CreateTransactionUseCase" \
          "Caso de uso principal. Orquesta: crear PENDING → chain validación → factory → strategy → actualizar estado → publicar evento Kafka." \
          "Spring @Service — application/usecase/"

        getTransactionsByAccountUC = component "GetTransactionsByAccountUseCase" \
          "Caso de uso de consulta. Retorna lista completa de transacciones de una cuenta ordenadas por timestamp DESC." \
          "Spring @Service — application/usecase/"

        # ── Dominio: Factory Method ───────────────────────────────────────────
        transactionFactory = component "TransactionFactory" \
          "Patrón Factory Method. Selecciona ConsignacionTransactionCreator o RetiroTransactionCreator según TransactionType. Crea Transaction con status PENDING." \
          "POJO — domain/model/factory/"

        # ── Dominio: Strategy ─────────────────────────────────────────────────
        processStrategy = component "ProcessTransactionStrategy" \
          "Patrón Strategy. ConsignacionStrategy llama C-REST-003 con operationType=CREDIT. RetiroStrategy con operationType=DEBIT. El valor operationType lo provee TransactionType.getOperationType(). CreateTransactionUseCase selecciona en runtime." \
          "POJO — domain/model/strategy/"

        # ── Dominio: Chain of Responsibility ─────────────────────────────────
        validationChain = component "TransactionValidationChain" \
          "Patrón Chain of Responsibility. Tres reglas: AccountExistsRule → AccountActiveRule → SufficientBalanceRule (solo RETIRO). Cualquier regla puede interrumpir la cadena." \
          "POJO — domain/validation/"

        # ── Puertos de Salida ─────────────────────────────────────────────────
        transactionRepositoryPort = component "TransactionRepositoryPort" \
          "Puerto de salida. Contrato del repositorio: save, findById, findByAccountId." \
          "Interface — domain/port/out/"

        productValidationPort = component "ProductValidationPort" \
          "Puerto de salida. Contrato para invocar C-REST-002 (validar cuenta)." \
          "Interface — domain/port/out/"

        productBalancePort = component "ProductBalancePort" \
          "Puerto de salida. Contrato para invocar C-REST-003 (actualizar saldo)." \
          "Interface — domain/port/out/"

        transactionEventPort = component "TransactionEventPort" \
          "Puerto de salida. Contrato para publicar el evento C-EVENT-001 en Kafka." \
          "Interface — domain/port/out/"

        # ── Adaptadores de Salida ─────────────────────────────────────────────
        productServiceClient = component "ProductServiceClient" \
          "Adaptador REST de salida. Implementa ProductValidationPort y ProductBalancePort. C-REST-002: GET /validation?operationType={CREDIT|DEBIT}&amount={n}. C-REST-003: POST /balance con body {amount, operationType}. Usa RestClient con Circuit Breaker Resilience4j. Fallback: ProductServiceUnavailableException → 503." \
          "Spring RestClient + Resilience4j — infrastructure/adapter/out/rest/"

        jpaAdapter = component "TransactionJpaAdapter" \
          "Adaptador JPA de salida. Implementa TransactionRepositoryPort usando TransactionJpaRepository (Spring Data). Usa TransactionMapper (MapStruct) para conversión." \
          "Spring @Repository — infrastructure/adapter/out/persistence/"

        kafkaPublisher = component "KafkaTransactionEventPublisher" \
          "Adaptador Kafka de salida. Implementa TransactionEventPort. Publica TransactionCompletedEvent al topic transaction.completed. En caso de fallo loguea el error (ver DEC-004)." \
          "Spring @Component + KafkaTemplate — infrastructure/adapter/out/messaging/"

        # ── Relaciones ────────────────────────────────────────────────────────

        # Controlador → Casos de Uso
        restController -> createTransactionUC     "POST /api/v1/transactions"
        restController -> getTransactionsByAccountUC "GET /api/v1/transactions?accountId"

        # CreateTransactionUseCase → Componentes de Dominio
        createTransactionUC -> transactionRepositoryPort "1. save(PENDING)"
        createTransactionUC -> validationChain            "2. ejecutar chain de validación"
        createTransactionUC -> transactionFactory         "3. preparar Transaction"
        createTransactionUC -> processStrategy            "4. ejecutar strategy (CREDIT/DEBIT)"
        createTransactionUC -> transactionRepositoryPort  "5. save(COMPLETED/FAILED)"
        createTransactionUC -> transactionEventPort       "6. publicar C-EVENT-001"

        # GetTransactionsByAccountUseCase → Repositorio
        getTransactionsByAccountUC -> transactionRepositoryPort "findByAccountId"

        # Chain → Puerto de Validación
        validationChain -> productValidationPort "AccountExistsRule: GET /api/v1/products/{id}/validation?operationType={CREDIT|DEBIT}&amount={n}"

        # Strategy → Puerto de Balance
        processStrategy -> productBalancePort "POST /api/v1/products/{id}/balance"

        # Puertos → Adaptadores de Salida
        transactionRepositoryPort -> jpaAdapter          "implementado por"
        productValidationPort     -> productServiceClient "implementado por"
        productBalancePort        -> productServiceClient "implementado por"
        transactionEventPort      -> kafkaPublisher       "implementado por"

        # Adaptadores → Infraestructura
        jpaAdapter      -> transactionDB "JPA / Hibernate"
      }
    }

    # Relaciones externas
    apiGateway           -> restController        "HTTP — enruta peticiones del cliente"
    clientApp            -> apiGateway            "POST /api/v1/transactions"
    productServiceClient -> productService        "C-REST-002: GET /api/v1/products/{id}/validation"
    productServiceClient -> productService        "C-REST-003: POST /api/v1/products/{id}/balance"
    kafkaPublisher       -> kafkaBroker           "topic: transaction.completed (C-EVENT-001)"
    restController       -> keycloak              "Valida JWT vía JWKS endpoint (KEYCLOAK_JWKS_URI)"
  }

  views {

    component transactionApp "TransactionServiceComponents" "Componentes internos de System-transaction-service" {
      include *
      autoLayout lr
    }

    styles {
      element "Database" {
        shape Cylinder
        background #1168bd
        color #ffffff
        fontSize 14
      }
      element "Component" {
        background #85bbf0
        color #000000
        fontSize 12
      }
      element "External System" {
        background #999999
        color #ffffff
        fontSize 12
      }
      element "Container" {
        background #438dd5
        color #ffffff
      }
    }

    theme default
  }
}
```

---

## Descripción de Componentes

| Componente | Capa | Patrón | Responsabilidad clave |
|------------|------|--------|----------------------|
| `TransactionController` | Infra (in) | Adaptador | Punto de entrada HTTP. Valida formato, delega |
| `CreateTransactionUseCase` | Aplicación | — | Orquesta el flujo completo: chain → factory → strategy → evento |
| `GetTransactionsByAccountUseCase` | Aplicación | — | Consulta transacciones por `accountId` |
| `TransactionFactory` | Dominio | Factory Method | Crea `Transaction` en `PENDING` según tipo |
| `ProcessTransactionStrategy` | Dominio | Strategy | Encapsula llamada a C-REST-003 según CREDIT/DEBIT |
| `TransactionValidationChain` | Dominio | Chain of Responsibility | Valida cuenta antes de procesar |
| `ProductServiceClient` | Infra (out) | Adaptador + Circuit Breaker | C-REST-002: query params `operationType` + `amount`. C-REST-003: body `{amount, operationType}`. Fallback 503 |
| `TransactionJpaAdapter` | Infra (out) | Adaptador | Persiste transacciones en `transaction_db` |
| `KafkaTransactionEventPublisher` | Infra (out) | Adaptador | Publica evento `transaction.completed` |
