# System-transaction-service — Índice del Servicio

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |

---

## Propósito

Microservicio responsable de procesar transacciones financieras (consignaciones y retiros) sobre cuentas. Actúa como orquestador del flujo transaccional: valida la cuenta en `product-service`, delega la actualización del saldo y publica el evento de transacción completada en Kafka para que `movements-service` registre el movimiento en MongoDB.

---

## Responsabilidades del Dominio

- Recibir y procesar solicitudes de `CONSIGNACION` y `RETIRO`
- Validar que la cuenta existe, está activa y tiene saldo suficiente (retiro) vía C-REST-002
- Actualizar el saldo en `product-service` vía C-REST-003 si la validación es exitosa
- Emitir el evento `C-EVENT-001` al topic `transaction.completed` si la actualización es exitosa
- Registrar el ciclo de vida completo de la transacción (`PENDING → COMPLETED / FAILED`) en `transaction_db`
- Almacenar el payload de la petición y la respuesta de la integración con `product-service` para trazabilidad

---

## Límites del Dominio (Bounded Context)

### Dentro del dominio
- Orquestación del flujo transaccional (validar → actualizar saldo → publicar evento)
- Ciclo de vida de la transacción (`PENDING`, `COMPLETED`, `FAILED`)
- Registro de auditoría de cada operación (request/response hacia `product-service`)

### Fuera del dominio
- Creación y gestión de cuentas → `System-product-service`
- Historial de movimientos y consulta de extractos → `System-movements-service`
- Autenticación y emisión de tokens → `System-security-service`
- Enrutamiento externo → `System-api-gateway`

---

## Registro del Servicio

| Atributo | Valor |
|----------|-------|
| Repositorio | `System-transaction-service` |
| Puerto | `8084` |
| Base de datos | `transaction_db` (PostgreSQL independiente) |
| Orden de implementación | 4 de 6 |

---

## Dependencias

### Consume (cliente REST)

| Contrato | Servicio Productor | Cuándo | Descripción |
|----------|--------------------|--------|-------------|
| C-REST-002 | `System-product-service` | Antes de procesar | Valida que la cuenta existe, está activa y tiene saldo suficiente |
| C-REST-003 | `System-product-service` | Después de validación exitosa | Actualiza el saldo de la cuenta (CREDIT / DEBIT) |

### Produce (evento Kafka)

| Contrato | Topic | Consumidor | Descripción |
|----------|-------|-----------|-------------|
| C-EVENT-001 | `transaction.completed` | `System-movements-service` | Notifica que una transacción fue procesada y persistida exitosamente |

---

## Documentos de esta Spec

| Documento | Descripción |
|-----------|-------------|
| [01-decisions.md](01-decisions.md) | Decisiones técnicas específicas y deuda técnica |
| [02-domain-model.md](02-domain-model.md) | Modelo de dominio, reglas de negocio, máquina de estados y schema de BD |
| [03-package-structure.md](03-package-structure.md) | Estructura de paquetes Java siguiendo arquitectura hexagonal |
| [04-c4-component-diagram.md](04-c4-component-diagram.md) | Diagrama C4 Level 3 — componentes internos del servicio |
| [05-gof-patterns.md](05-gof-patterns.md) | Documentación completa de los 3 patrones GOF |
| [06-sequence-diagrams.md](06-sequence-diagrams.md) | Diagramas de secuencia de los flujos principales |
| [../openapi-draft.yaml](../openapi-draft.yaml) | Contrato OpenAPI 3.0 del servicio (Fase 2) |
