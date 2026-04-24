# System-transaction-service — Estructura de Paquetes

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |

Estructura basada en arquitectura hexagonal definida en `07-global-decisions.md` (ADR-002).
Las dependencias fluyen hacia adentro: `infrastructure` → `application` → `domain`. El dominio no conoce a nadie.

---

## Árbol de Paquetes

```
com.System.transaction/
│
├── domain/                                              ← Sin dependencias de Spring/JPA/frameworks
│   ├── model/
│   │   ├── Transaction.java                             ← Entidad raíz del agregado
│   │   └── enums/
│   │       ├── TransactionType.java                     ← CONSIGNACION, RETIRO
│   │       └── TransactionStatus.java                   ← PENDING, COMPLETED, FAILED
│   │
│   ├── model/factory/
│   │   ├── TransactionFactory.java                      ← Selecciona creator según TransactionType
│   │   ├── ConsignacionTransactionCreator.java          ← Crea Transaction tipo CONSIGNACION
│   │   └── RetiroTransactionCreator.java                ← Crea Transaction tipo RETIRO
│   │
│   ├── model/strategy/
│   │   ├── ProcessTransactionStrategy.java              ← Interface del patrón Strategy
│   │   ├── ConsignacionStrategy.java                    ← Ejecuta CREDIT en C-REST-003
│   │   └── RetiroStrategy.java                          ← Ejecuta DEBIT en C-REST-003
│   │
│   ├── port/
│   │   ├── in/
│   │   │   ├── CreateTransactionUseCase.java            ← Puerto de entrada: procesar transacción
│   │   │   └── GetTransactionsByAccountUseCase.java     ← Puerto de entrada: consultar por cuenta
│   │   └── out/
│   │       ├── TransactionRepositoryPort.java           ← Contrato del repositorio de transacciones
│   │       ├── ProductValidationPort.java               ← Contrato para C-REST-002
│   │       ├── ProductBalancePort.java                  ← Contrato para C-REST-003
│   │       └── TransactionEventPort.java                ← Contrato para publicar C-EVENT-001
│   │
│   └── validation/
│       ├── TransactionBusinessRule.java                 ← Clase abstracta base de la cadena
│       ├── AccountExistsRule.java                       ← Regla 1: cuenta existe (C-REST-002)
│       ├── AccountActiveRule.java                       ← Regla 2: cuenta en estado ACTIVA
│       └── SufficientBalanceRule.java                   ← Regla 3: saldo >= amount (solo RETIRO)
│
├── application/
│   └── usecase/
│       ├── CreateTransactionUseCaseImpl.java            ← Orquesta chain + factory + strategy + evento
│       └── GetTransactionsByAccountUseCaseImpl.java     ← Consulta transacciones por accountId
│
└── infrastructure/
    ├── adapter/
    │   ├── in/
    │   │   └── rest/
    │   │       ├── TransactionController.java           ← @RestController — adaptador de entrada HTTP
    │   │       └── dto/
    │   │           ├── CreateTransactionRequest.java    ← {accountId, transactionType, amount}
    │   │           └── TransactionResponse.java         ← Respuesta con todos los campos de Transaction
    │   │
    │   └── out/
    │       ├── persistence/
    │       │   ├── TransactionJpaEntity.java            ← @Entity — representación JPA
    │       │   ├── TransactionJpaRepository.java        ← Spring Data JpaRepository
    │       │   └── TransactionJpaAdapter.java           ← Implementa TransactionRepositoryPort
    │       │
    │       ├── rest/
    │       │   ├── ProductServiceClient.java            ← Implementa ProductValidationPort y ProductBalancePort
    │       │   └── dto/
    │       │       ├── AccountValidationResponse.java   ← Respuesta de C-REST-002
    │       │       ├── UpdateBalanceRequest.java        ← Request hacia C-REST-003
    │       │       └── UpdateBalanceResponse.java       ← Respuesta de C-REST-003
    │       │
    │       └── messaging/
    │           ├── KafkaTransactionEventPublisher.java  ← Implementa TransactionEventPort
    │           └── dto/
    │               └── TransactionCompletedEvent.java   ← Schema del evento C-EVENT-001
    │
    ├── config/
    │   ├── SecurityConfig.java                          ← oauth2ResourceServer().jwt() + KEYCLOAK_JWKS_URI
    │   ├── ResilienceConfig.java                        ← Circuit Breaker para C-REST-002 y C-REST-003
    │   ├── RestClientConfig.java                        ← Bean RestClient con timeout configurado
    │   └── KafkaProducerConfig.java                     ← Configuración Kafka producer
    │
    ├── exception/
    │   ├── GlobalExceptionHandler.java                  ← @RestControllerAdvice — ErrorResponse estándar
    │   ├── AccountNotFoundException.java                ← → HTTP 404
    │   ├── AccountInactiveException.java                ← → HTTP 422
    │   ├── InsufficientBalanceException.java            ← → HTTP 422
    │   └── ProductServiceUnavailableException.java      ← → HTTP 503
    │
    ├── mapper/
    │   └── TransactionMapper.java                       ← MapStruct: Transaction ↔ JpaEntity ↔ DTOs
    │
    └── migration/
        └── db/
            └── changelog/
                ├── db.changelog-master.xml              ← Archivo maestro Liquibase
                └── V1__create_transactions_table.sql    ← Creación de tabla transactions
```

---

## Responsabilidades por Capa

### `domain/` — Núcleo del sistema
> Regla: **cero imports** de `org.springframework`, `jakarta.persistence` o cualquier framework.

| Paquete | Responsabilidad |
|---------|----------------|
| `domain/model/` | Entidad `Transaction` con sus enums. Lógica de negocio pura |
| `domain/model/factory/` | **Factory Method**: `TransactionFactory` selecciona el creator según `TransactionType`. Crea `Transaction` en estado `PENDING` |
| `domain/model/strategy/` | **Strategy**: `ConsignacionStrategy` llama C-REST-003 con `CREDIT`; `RetiroStrategy` con `DEBIT`. `CreateTransactionUseCaseImpl` selecciona en runtime |
| `domain/port/in/` | Interfaces de casos de uso. Definen el contrato que el controlador usa para comunicarse con la aplicación |
| `domain/port/out/` | Interfaces de repositorio, clientes REST y publicación de eventos. El dominio las define; la infraestructura las implementa |
| `domain/validation/` | **Chain of Responsibility**: `AccountExistsRule → AccountActiveRule → SufficientBalanceRule`. Cada regla puede interrumpir la cadena |

### `application/` — Orquestación

| Paquete | Responsabilidad |
|---------|----------------|
| `application/usecase/` | Coordina el flujo completo: crear PENDING → ejecutar chain → ejecutar strategy → actualizar estado → publicar evento. Anota con `@Service` |

### `infrastructure/` — Adaptadores y configuración

| Paquete | Responsabilidad |
|---------|----------------|
| `adapter/in/rest/` | Recibe peticiones HTTP, valida con `@Valid`, delega a puertos de entrada |
| `adapter/out/persistence/` | Implementa `TransactionRepositoryPort` vía Spring Data JPA |
| `adapter/out/rest/` | Implementa `ProductValidationPort` y `ProductBalancePort`. Usa `RestClient` + Circuit Breaker |
| `adapter/out/messaging/` | Implementa `TransactionEventPort`. Publica `TransactionCompletedEvent` al topic `transaction.completed` |
| `config/` | Spring Security, Resilience4j, RestClient, Kafka Producer |
| `exception/` | `@RestControllerAdvice` centralizado. Mapea excepciones de dominio a `ErrorResponse` estándar |
| `mapper/` | `TransactionMapper` con MapStruct. Mapeo entre `Transaction` ↔ `TransactionJpaEntity` ↔ DTOs |
| `migration/` | Changelogs Liquibase. Prohibido `ddl-auto=create` o `update` |
