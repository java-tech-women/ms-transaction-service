# TASK-02: Capa de Dominio (TDD Obligatorio)

| Versión | Fecha | Autor |
|---------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico |

> **Regla TDD:** Para cada task: escribe el test primero (RED) → implementa hasta que pase (GREEN) → refactoriza (REFACTOR).
> El dominio no debe tener imports de `org.springframework`, `jakarta.persistence` ni ningún framework.

---

## TASK-02-001: Entidad `Transaction` y Enums

### Test primero

**`TransactionTest.java`**
```java
package com.System.transaction.domain.model;

class TransactionTest {

    @Test
    void debería_crear_transaction_con_valores_iniciales_correctos() {
        Transaction t = Transaction.builder()
            .id(UUID.randomUUID())
            .accountId(UUID.randomUUID())
            .transactionType(TransactionType.CONSIGNACION)
            .amount(new BigDecimal("200.00"))
            .status(TransactionStatus.PENDING)
            .timestamp(LocalDateTime.now())
            .build();

        assertThat(t.getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(t.getBalanceBefore()).isNull();
        assertThat(t.getBalanceAfter()).isNull();
        assertThat(t.getRequestPayload()).isNull();
        assertThat(t.getResponsePayload()).isNull();
    }

    @Test
    void debería_completar_transaction_con_balances_y_payloads() {
        Transaction t = Transaction.builder()
            .id(UUID.randomUUID())
            .accountId(UUID.randomUUID())
            .transactionType(TransactionType.RETIRO)
            .amount(new BigDecimal("100.00"))
            .status(TransactionStatus.PENDING)
            .timestamp(LocalDateTime.now())
            .build();

        t.complete(new BigDecimal("500.00"), new BigDecimal("400.00"), "{req}", "{res}");

        assertThat(t.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(t.getBalanceBefore()).isEqualByComparingTo("500.00");
        assertThat(t.getBalanceAfter()).isEqualByComparingTo("400.00");
    }

    @Test
    void debería_marcar_transaction_como_failed() {
        Transaction t = Transaction.builder()
            .id(UUID.randomUUID())
            .accountId(UUID.randomUUID())
            .transactionType(TransactionType.CONSIGNACION)
            .amount(new BigDecimal("200.00"))
            .status(TransactionStatus.PENDING)
            .timestamp(LocalDateTime.now())
            .build();

        t.fail();

        assertThat(t.getStatus()).isEqualTo(TransactionStatus.FAILED);
    }
}
```

### Implementación

**`Transaction.java`** — `domain/model/`
```java
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Transaction {
    private UUID id;
    private UUID accountId;
    private TransactionType transactionType;
    private BigDecimal amount;
    private BigDecimal balanceBefore;
    private BigDecimal balanceAfter;
    private TransactionStatus status;
    private String requestPayload;
    private String responsePayload;
    private LocalDateTime timestamp;

    public void complete(BigDecimal balanceBefore, BigDecimal balanceAfter,
                         String requestPayload, String responsePayload) {
        this.status = TransactionStatus.COMPLETED;
        this.balanceBefore = balanceBefore;
        this.balanceAfter = balanceAfter;
        this.requestPayload = requestPayload;
        this.responsePayload = responsePayload;
    }

    public void fail() {
        this.status = TransactionStatus.FAILED;
    }

    public void setBalanceBefore(BigDecimal balanceBefore) {
        this.balanceBefore = balanceBefore;
    }
}
```

**`TransactionType.java`** — `domain/model/enums/`
```java
public enum TransactionType {
    CONSIGNACION, RETIRO
}
```

**`TransactionStatus.java`** — `domain/model/enums/`
```java
public enum TransactionStatus {
    PENDING, COMPLETED, FAILED
}
```

### Criterios de Aceptación
- [ ] Tests pasan (GREEN)
- [ ] `Transaction` no tiene imports de Spring/JPA
- [ ] Los métodos `complete()` y `fail()` encapsulan las transiciones de estado

---

## TASK-02-002: Factory Method — `TransactionFactory`

### Test primero

**`TransactionFactoryTest.java`**
```java
package com.System.transaction.domain.model.factory;

class TransactionFactoryTest {

    private TransactionFactory factory;
    private UUID accountId;
    private BigDecimal amount;

    @BeforeEach
    void setUp() {
        factory = new TransactionFactory(
            new ConsignacionTransactionCreator(),
            new RetiroTransactionCreator()
        );
        accountId = UUID.randomUUID();
        amount = new BigDecimal("200.00");
    }

    @Test
    void debería_crear_consignacion_con_status_pending() {
        Transaction t = factory.create(TransactionType.CONSIGNACION, accountId, amount);

        assertThat(t.getTransactionType()).isEqualTo(TransactionType.CONSIGNACION);
        assertThat(t.getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(t.getAmount()).isEqualByComparingTo("200.00");
        assertThat(t.getAccountId()).isEqualTo(accountId);
        assertThat(t.getId()).isNotNull();
        assertThat(t.getTimestamp()).isNotNull();
        assertThat(t.getBalanceBefore()).isNull();
        assertThat(t.getBalanceAfter()).isNull();
    }

    @Test
    void debería_crear_retiro_con_status_pending() {
        Transaction t = factory.create(TransactionType.RETIRO, accountId, amount);

        assertThat(t.getTransactionType()).isEqualTo(TransactionType.RETIRO);
        assertThat(t.getStatus()).isEqualTo(TransactionStatus.PENDING);
    }

    @Test
    void debería_generar_ids_únicos_para_cada_transaccion() {
        Transaction t1 = factory.create(TransactionType.CONSIGNACION, accountId, amount);
        Transaction t2 = factory.create(TransactionType.CONSIGNACION, accountId, amount);

        assertThat(t1.getId()).isNotEqualTo(t2.getId());
    }
}
```

### Implementación

**`TransactionCreator.java`** (interface) — `domain/model/factory/`
```java
public interface TransactionCreator {
    Transaction create(UUID accountId, BigDecimal amount);
}
```

**`ConsignacionTransactionCreator.java`**
```java
public class ConsignacionTransactionCreator implements TransactionCreator {
    @Override
    public Transaction create(UUID accountId, BigDecimal amount) {
        return Transaction.builder()
            .id(UUID.randomUUID())
            .accountId(accountId)
            .transactionType(TransactionType.CONSIGNACION)
            .amount(amount)
            .status(TransactionStatus.PENDING)
            .timestamp(LocalDateTime.now())
            .build();
    }
}
```

**`RetiroTransactionCreator.java`**
```java
public class RetiroTransactionCreator implements TransactionCreator {
    @Override
    public Transaction create(UUID accountId, BigDecimal amount) {
        return Transaction.builder()
            .id(UUID.randomUUID())
            .accountId(accountId)
            .transactionType(TransactionType.RETIRO)
            .amount(amount)
            .status(TransactionStatus.PENDING)
            .timestamp(LocalDateTime.now())
            .build();
    }
}
```

**`TransactionFactory.java`**
```java
public class TransactionFactory {
    private final Map<TransactionType, TransactionCreator> creators;

    public TransactionFactory(ConsignacionTransactionCreator consignacion,
                               RetiroTransactionCreator retiro) {
        this.creators = Map.of(
            TransactionType.CONSIGNACION, consignacion,
            TransactionType.RETIRO, retiro
        );
    }

    public Transaction create(TransactionType type, UUID accountId, BigDecimal amount) {
        TransactionCreator creator = creators.get(type);
        if (creator == null) {
            throw new IllegalArgumentException("No creator registered for type: " + type);
        }
        return creator.create(accountId, amount);
    }
}
```

### Criterios de Aceptación
- [ ] Tests pasan (GREEN)
- [ ] `TransactionFactory` sin imports de Spring/JPA
- [ ] `id` y `timestamp` son autogenerados en cada creator

---

## TASK-02-003: Strategy — `ProcessTransactionStrategy`

### Test primero

**`ConsignacionStrategyTest.java`**
```java
package com.System.transaction.domain.model.strategy;

class ConsignacionStrategyTest {

    @Mock
    private ProductBalancePort productBalancePort;

    @InjectMocks
    private ConsignacionStrategy strategy;

    @Test
    void debería_soportar_solo_consignacion() {
        assertThat(strategy.supports(TransactionType.CONSIGNACION)).isTrue();
        assertThat(strategy.supports(TransactionType.RETIRO)).isFalse();
    }

    @Test
    void debería_llamar_product_service_con_CREDIT_y_retornar_respuesta() {
        UUID accountId = UUID.randomUUID();
        BigDecimal amount = new BigDecimal("200.00");
        Transaction transaction = buildPendingTransaction(accountId, amount, TransactionType.CONSIGNACION);
        AccountValidationResponse validation = buildValidationResponse(accountId, "ACTIVA", new BigDecimal("500.00"));

        UpdateBalanceResponse expected = new UpdateBalanceResponse(accountId, new BigDecimal("500.00"), new BigDecimal("700.00"), "CREDIT");
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(expected);

        UpdateBalanceResponse result = strategy.execute(transaction, validation);

        assertThat(result.newBalance()).isEqualByComparingTo("700.00");
        verify(productBalancePort).updateBalance(eq(accountId),
            argThat(req -> req.operationType().equals("CREDIT") &&
                          req.amount().compareTo(amount) == 0));
    }
}
```

**`RetiroStrategyTest.java`**
```java
class RetiroStrategyTest {

    @Mock
    private ProductBalancePort productBalancePort;

    @InjectMocks
    private RetiroStrategy strategy;

    @Test
    void debería_soportar_solo_retiro() {
        assertThat(strategy.supports(TransactionType.RETIRO)).isTrue();
        assertThat(strategy.supports(TransactionType.CONSIGNACION)).isFalse();
    }

    @Test
    void debería_llamar_product_service_con_DEBIT() {
        UUID accountId = UUID.randomUUID();
        BigDecimal amount = new BigDecimal("100.00");
        Transaction transaction = buildPendingTransaction(accountId, amount, TransactionType.RETIRO);
        AccountValidationResponse validation = buildValidationResponse(accountId, "ACTIVA", new BigDecimal("500.00"));

        UpdateBalanceResponse expected = new UpdateBalanceResponse(accountId, new BigDecimal("500.00"), new BigDecimal("400.00"), "DEBIT");
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(expected);

        UpdateBalanceResponse result = strategy.execute(transaction, validation);

        assertThat(result.newBalance()).isEqualByComparingTo("400.00");
        verify(productBalancePort).updateBalance(eq(accountId),
            argThat(req -> req.operationType().equals("DEBIT")));
    }
}
```

### Implementación

**`ProcessTransactionStrategy.java`** (interface) — `domain/model/strategy/`
```java
public interface ProcessTransactionStrategy {
    UpdateBalanceResponse execute(Transaction transaction, AccountValidationResponse validationResponse);
    boolean supports(TransactionType type);
}
```

**`ConsignacionStrategy.java`**
```java
@RequiredArgsConstructor
public class ConsignacionStrategy implements ProcessTransactionStrategy {
    private final ProductBalancePort productBalancePort;

    @Override
    public UpdateBalanceResponse execute(Transaction transaction, AccountValidationResponse validationResponse) {
        UpdateBalanceRequest request = new UpdateBalanceRequest(transaction.getAmount(), "CREDIT");
        return productBalancePort.updateBalance(transaction.getAccountId(), request);
    }

    @Override
    public boolean supports(TransactionType type) {
        return TransactionType.CONSIGNACION.equals(type);
    }
}
```

**`RetiroStrategy.java`**
```java
@RequiredArgsConstructor
public class RetiroStrategy implements ProcessTransactionStrategy {
    private final ProductBalancePort productBalancePort;

    @Override
    public UpdateBalanceResponse execute(Transaction transaction, AccountValidationResponse validationResponse) {
        UpdateBalanceRequest request = new UpdateBalanceRequest(transaction.getAmount(), "DEBIT");
        return productBalancePort.updateBalance(transaction.getAccountId(), request);
    }

    @Override
    public boolean supports(TransactionType type) {
        return TransactionType.RETIRO.equals(type);
    }
}
```

### Criterios de Aceptación
- [ ] Tests pasan (GREEN)
- [ ] `supports()` retorna `true` únicamente para el tipo correcto
- [ ] `ConsignacionStrategy` siempre envía `operationType: CREDIT`
- [ ] `RetiroStrategy` siempre envía `operationType: DEBIT`

---

## TASK-02-004: Chain of Responsibility — Reglas de Validación

### Test primero

**`AccountExistsRuleTest.java`**
```java
class AccountExistsRuleTest {

    @Mock
    private ProductValidationPort productValidationPort;

    private AccountExistsRule rule;

    @BeforeEach
    void setUp() {
        rule = new AccountExistsRule(productValidationPort);
    }

    @Test
    void debería_pasar_cuando_la_cuenta_existe() {
        UUID accountId = UUID.randomUUID();
        CreateTransactionRequest request = new CreateTransactionRequest(accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));
        ValidationContext context = new ValidationContext();

        AccountValidationResponse response = new AccountValidationResponse(accountId, "ACTIVA", new BigDecimal("500.00"), "CUENTA_AHORROS");
        when(productValidationPort.validate(accountId)).thenReturn(response);

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
        assertThat(context.getAccountValidationResponse()).isNotNull();
        assertThat(context.getAccountValidationResponse().currentBalance()).isEqualByComparingTo("500.00");
    }

    @Test
    void debería_lanzar_AccountNotFoundException_cuando_cuenta_no_existe() {
        UUID accountId = UUID.randomUUID();
        CreateTransactionRequest request = new CreateTransactionRequest(accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));
        ValidationContext context = new ValidationContext();

        when(productValidationPort.validate(accountId)).thenThrow(new AccountNotFoundException(accountId));

        assertThatThrownBy(() -> rule.validate(request, context))
            .isInstanceOf(AccountNotFoundException.class);
    }
}
```

**`AccountActiveRuleTest.java`**
```java
class AccountActiveRuleTest {

    private AccountActiveRule rule;

    @BeforeEach
    void setUp() {
        rule = new AccountActiveRule();
    }

    @Test
    void debería_pasar_cuando_cuenta_está_ACTIVA() {
        ValidationContext context = buildContext("ACTIVA", new BigDecimal("500.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    @Test
    void debería_lanzar_AccountInactiveException_cuando_cuenta_INACTIVA() {
        ValidationContext context = buildContext("INACTIVA", new BigDecimal("500.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        assertThatThrownBy(() -> rule.validate(request, context))
            .isInstanceOf(AccountInactiveException.class);
    }

    @Test
    void debería_lanzar_AccountInactiveException_cuando_cuenta_CANCELADA() {
        ValidationContext context = buildContext("CANCELADA", BigDecimal.ZERO);
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        assertThatThrownBy(() -> rule.validate(request, context))
            .isInstanceOf(AccountInactiveException.class);
    }
}
```

**`SufficientBalanceRuleTest.java`**
```java
class SufficientBalanceRuleTest {

    private SufficientBalanceRule rule;

    @BeforeEach
    void setUp() {
        rule = new SufficientBalanceRule();
    }

    @Test
    void debería_pasar_retiro_cuando_saldo_es_suficiente() {
        ValidationContext context = buildContext("ACTIVA", new BigDecimal("500.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.RETIRO, new BigDecimal("300.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    @Test
    void debería_lanzar_InsufficientBalanceException_cuando_saldo_insuficiente() {
        ValidationContext context = buildContext("ACTIVA", new BigDecimal("200.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.RETIRO, new BigDecimal("500.00"));

        assertThatThrownBy(() -> rule.validate(request, context))
            .isInstanceOf(InsufficientBalanceException.class);
    }

    @Test
    void debería_pasar_consignacion_sin_verificar_saldo() {
        ValidationContext context = buildContext("ACTIVA", BigDecimal.ZERO);
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("999.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    @Test
    void debería_pasar_retiro_cuando_saldo_es_exactamente_igual_al_monto() {
        ValidationContext context = buildContext("ACTIVA", new BigDecimal("100.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.RETIRO, new BigDecimal("100.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }
}
```

### Implementación

**`TransactionBusinessRule.java`** — `domain/validation/`
```java
public abstract class TransactionBusinessRule {
    private TransactionBusinessRule next;

    public TransactionBusinessRule setNext(TransactionBusinessRule next) {
        this.next = next;
        return next;
    }

    public abstract void validate(CreateTransactionRequest request, ValidationContext context);

    protected void passToNext(CreateTransactionRequest request, ValidationContext context) {
        if (next != null) {
            next.validate(request, context);
        }
    }
}
```

**`ValidationContext.java`**
```java
@Getter
@Setter
public class ValidationContext {
    private AccountValidationResponse accountValidationResponse;
}
```

**`AccountExistsRule.java`**
```java
@RequiredArgsConstructor
public class AccountExistsRule extends TransactionBusinessRule {
    private final ProductValidationPort productValidationPort;

    @Override
    public void validate(CreateTransactionRequest request, ValidationContext context) {
        AccountValidationResponse response = productValidationPort.validate(request.accountId());
        context.setAccountValidationResponse(response);
        passToNext(request, context);
    }
}
```

**`AccountActiveRule.java`**
```java
public class AccountActiveRule extends TransactionBusinessRule {
    @Override
    public void validate(CreateTransactionRequest request, ValidationContext context) {
        String status = context.getAccountValidationResponse().status();
        if (!"ACTIVA".equals(status)) {
            throw new AccountInactiveException(status);
        }
        passToNext(request, context);
    }
}
```

**`SufficientBalanceRule.java`**
```java
public class SufficientBalanceRule extends TransactionBusinessRule {
    @Override
    public void validate(CreateTransactionRequest request, ValidationContext context) {
        if (TransactionType.RETIRO.equals(request.transactionType())) {
            BigDecimal currentBalance = context.getAccountValidationResponse().currentBalance();
            if (currentBalance.compareTo(request.amount()) < 0) {
                throw new InsufficientBalanceException(currentBalance, request.amount());
            }
        }
        passToNext(request, context);
    }
}
```

### Criterios de Aceptación
- [ ] 10 tests pasan (GREEN)
- [ ] `SufficientBalanceRule` no verifica saldo para `CONSIGNACION`
- [ ] El chain se interrumpe al primer fallo (excepción propagada)
- [ ] `ValidationContext` almacena la respuesta de C-REST-002 para uso en reglas posteriores
