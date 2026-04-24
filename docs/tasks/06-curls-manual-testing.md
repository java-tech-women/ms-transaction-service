# TASK-06: cURLs para Pruebas Manuales

| Versión | Fecha | Autor |
|---------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico |

> **Prerequisitos:**
> - `docker-compose up -d` ejecutado correctamente
> - Keycloak configurado con realm `System`, client `System-client` y usuario de prueba
> - `System-product-service` corriendo en puerto `8083` con una cuenta válida creada
> - `System-transaction-service` corriendo en puerto `8084`

---

## Variables de entorno para los cURLs

```bash
export BASE_URL="http://localhost:8084"
export KEYCLOAK_URL="http://localhost:8080"
export REALM="System"
export CLIENT_ID="System-client"
export CLIENT_SECRET="your-client-secret"
export USERNAME="test-user"
export PASSWORD="test-password"

# UUID de una cuenta existente en product-service (reemplazar con valor real)
export ACCOUNT_ID="3fa85f64-5717-4562-b3fc-2c963f66afa6"
```

---

## CURL-01: Obtener Token de Keycloak

```bash
TOKEN=$(curl -s -X POST \
  "${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=password" \
  -d "client_id=${CLIENT_ID}" \
  -d "client_secret=${CLIENT_SECRET}" \
  -d "username=${USERNAME}" \
  -d "password=${PASSWORD}" \
  | jq -r '.access_token')

echo "Token obtenido: ${TOKEN:0:50}..."
```

**Respuesta esperada:**
```json
{
  "access_token": "eyJhbGciOiJSUzI1NiIsInR5...",
  "expires_in": 300,
  "token_type": "Bearer",
  "scope": "profile email"
}
```

---

## CURL-02: Crear Consignación — Happy Path

```bash
curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "'"${ACCOUNT_ID}"'",
    "transactionType": "CONSIGNACION",
    "amount": 200.00
  }' | jq .
```

**Respuesta esperada — HTTP 201:**
```json
{
  "id": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "transactionType": "CONSIGNACION",
  "amount": 200.00,
  "balanceBefore": 500.00,
  "balanceAfter": 700.00,
  "status": "COMPLETED",
  "requestPayload": {
    "amount": 200.00,
    "operationType": "CREDIT"
  },
  "responsePayload": {
    "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
    "previousBalance": 500.00,
    "newBalance": 700.00,
    "operationType": "CREDIT"
  },
  "timestamp": "2026-04-20T15:30:00Z"
}
```

---

## CURL-03: Crear Retiro — Happy Path

```bash
curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "'"${ACCOUNT_ID}"'",
    "transactionType": "RETIRO",
    "amount": 150.00
  }' | jq .
```

**Respuesta esperada — HTTP 201:**
```json
{
  "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "transactionType": "RETIRO",
  "amount": 150.00,
  "balanceBefore": 700.00,
  "balanceAfter": 550.00,
  "status": "COMPLETED",
  "requestPayload": {
    "amount": 150.00,
    "operationType": "DEBIT"
  },
  "responsePayload": {
    "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
    "previousBalance": 700.00,
    "newBalance": 550.00,
    "operationType": "DEBIT"
  },
  "timestamp": "2026-04-20T15:31:00Z"
}
```

---

## CURL-04: Cuenta Inexistente — Error 404

```bash
curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "00000000-0000-0000-0000-000000000000",
    "transactionType": "CONSIGNACION",
    "amount": 100.00
  }' | jq .
```

**Respuesta esperada — HTTP 404:**
```json
{
  "timestamp": "2026-04-20T15:32:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Cuenta no encontrada con id: 00000000-0000-0000-0000-000000000000",
  "path": "/api/v1/transactions"
}
```

> **Verificación adicional:** La transacción debe existir en `transaction_db` con `status = 'FAILED'`.

---

## CURL-05: Cuenta Inactiva — Error 422

> Prerequisito: La cuenta `ACCOUNT_ID_INACTIVE` debe estar en estado `INACTIVA` en product-service.

```bash
export ACCOUNT_ID_INACTIVE="aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "'"${ACCOUNT_ID_INACTIVE}"'",
    "transactionType": "CONSIGNACION",
    "amount": 100.00
  }' | jq .
```

**Respuesta esperada — HTTP 422:**
```json
{
  "timestamp": "2026-04-20T15:33:00Z",
  "status": 422,
  "error": "Unprocessable Entity",
  "message": "La cuenta no está activa. Estado actual: INACTIVA",
  "path": "/api/v1/transactions"
}
```

---

## CURL-06: Retiro con Saldo Insuficiente — Error 422

```bash
curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "'"${ACCOUNT_ID}"'",
    "transactionType": "RETIRO",
    "amount": 999999.00
  }' | jq .
```

**Respuesta esperada — HTTP 422:**
```json
{
  "timestamp": "2026-04-20T15:34:00Z",
  "status": 422,
  "error": "Unprocessable Entity",
  "message": "Saldo insuficiente. Saldo disponible: $550.00. Monto solicitado: $999999.00",
  "path": "/api/v1/transactions"
}
```

---

## CURL-07: Validación de Formato — Amount inválido — Error 400

```bash
curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "'"${ACCOUNT_ID}"'",
    "transactionType": "CONSIGNACION",
    "amount": -50.00
  }' | jq .
```

**Respuesta esperada — HTTP 400:**
```json
{
  "timestamp": "2026-04-20T15:35:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "amount: amount debe ser mayor a 0",
  "path": "/api/v1/transactions"
}
```

---

## CURL-08: Sin Token JWT — Error 401

```bash
curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "'"${ACCOUNT_ID}"'",
    "transactionType": "CONSIGNACION",
    "amount": 100.00
  }' | jq .
```

**Respuesta esperada — HTTP 401:**
```json
{
  "timestamp": "2026-04-20T15:36:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Token de autenticación inválido o expirado",
  "path": "/api/v1/transactions"
}
```

---

## CURL-09: GET Transacciones por Cuenta — Con resultados

```bash
curl -s -X GET "${BASE_URL}/api/v1/transactions?accountId=${ACCOUNT_ID}" \
  -H "Authorization: Bearer ${TOKEN}" | jq .
```

**Respuesta esperada — HTTP 200:**
```json
[
  {
    "id": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
    "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
    "transactionType": "RETIRO",
    "amount": 150.00,
    "balanceBefore": 700.00,
    "balanceAfter": 550.00,
    "status": "COMPLETED",
    "timestamp": "2026-04-20T15:31:00Z"
  },
  {
    "id": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
    "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
    "transactionType": "CONSIGNACION",
    "amount": 200.00,
    "balanceBefore": 500.00,
    "balanceAfter": 700.00,
    "status": "COMPLETED",
    "timestamp": "2026-04-20T15:30:00Z"
  }
]
```

> **Nota:** Lista ordenada por `timestamp DESC` (transacción más reciente primero).

---

## CURL-10: GET Transacciones — Cuenta sin transacciones

```bash
curl -s -X GET "${BASE_URL}/api/v1/transactions?accountId=ffffffff-ffff-ffff-ffff-ffffffffffff" \
  -H "Authorization: Bearer ${TOKEN}" | jq .
```

**Respuesta esperada — HTTP 200:**
```json
[]
```

---

## CURL-11: GET Transacciones — Sin accountId — Error 400

```bash
curl -s -X GET "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" | jq .
```

**Respuesta esperada — HTTP 400:**
```json
{
  "timestamp": "2026-04-20T15:37:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Required request parameter 'accountId' for method parameter type UUID is not present",
  "path": "/api/v1/transactions"
}
```

---

## CURL-12: Verificar Circuit Breaker abierto — Error 503

> Para simular: detener `System-product-service` y ejecutar varias peticiones hasta abrir el circuito.

```bash
# Detener product-service
docker stop System-product-service

# Enviar petición — Circuit Breaker se abrirá tras el umbral configurado
curl -s -X POST "${BASE_URL}/api/v1/transactions" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "'"${ACCOUNT_ID}"'",
    "transactionType": "CONSIGNACION",
    "amount": 100.00
  }' | jq .
```

**Respuesta esperada — HTTP 503:**
```json
{
  "timestamp": "2026-04-20T15:38:00Z",
  "status": 503,
  "error": "Service Unavailable",
  "message": "El servicio de productos no está disponible. Intente nuevamente más tarde.",
  "path": "/api/v1/transactions"
}
```

**Verificar estado del Circuit Breaker:**
```bash
curl -s "${BASE_URL}/actuator/health" | jq '.components.circuitBreakers'
```

**Respuesta esperada:**
```json
{
  "status": "DOWN",
  "details": {
    "productValidation": {
      "status": "CIRCUIT_OPEN",
      "details": {
        "failureRate": "60.0%",
        "slowCallRate": "0.0%",
        "bufferedCalls": 10,
        "state": "OPEN"
      }
    }
  }
}
```

---

## Secuencia de Prueba Recomendada

```bash
# 1. Obtener token
source <(echo 'export TOKEN=$(curl -s -X POST ...)')

# 2. Verificar que el servicio responde
curl -s ${BASE_URL}/actuator/health | jq .

# 3. Ejecutar happy paths
# CURL-02 → CURL-03

# 4. Verificar en BD que las transacciones están COMPLETED
# psql -h localhost -p 5434 -U transaction_user -d transaction_db
# SELECT id, transaction_type, status, balance_before, balance_after FROM transactions;

# 5. Ejecutar casos de error
# CURL-04 → CURL-05 → CURL-06 → CURL-07 → CURL-08

# 6. Verificar GET
# CURL-09 → CURL-10 → CURL-11

# 7. Verificar evento Kafka (requiere kafka-console-consumer)
kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 \
  --topic transaction.completed \
  --from-beginning \
  --max-messages 5
```
