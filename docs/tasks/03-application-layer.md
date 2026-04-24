# TASK-03: Capa de Aplicación (TDD Obligatorio)

| Versión | Fecha | Autor |
|---------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico |

> **Regla TDD:** Escribe el test primero (RED) → implementa (GREEN) → refactoriza.
> Los casos de uso usan mocks de todos los puertos de salida. Sin contexto de Spring.

---

## TASK-03-001: Puertos de Entrada y Salida

### Descripción
Definir todas las interfaces de puertos. Son contratos puros — sin lógica, sin anotaciones de framework.

### Puertos de Entrada — `domain/port/in/`

**`CreateTransactionUseCase.java`**
```java
public interface CreateTransactionUseCase {
    Transaction execute(CreateTransactionRequest request);
}
```

**`GetTransactionsByAccountUseCase.java`**
```java
public interface GetTransactionsByAccountUseCase {
    List<Transaction> execute(UUID accountId);
}
```

### Puertos de Salida — `domain/port/out/`

**`TransactionRepositoryPort.java`**
```java
public interface TransactionRepositoryPort {
    Transaction save(Transaction transaction);
    Optional<Transaction> findById(UUID id);
    List<Transaction> findByAccountId(UUID accountId);
}
```

**`ProductValidationPort.java`**
```java
public interface ProductValidationPort {
    AccountValidationResponse validate(UUID accountId);
}
```

**`ProductBalancePort.java`**
```java
public interface ProductBalancePort {
    UpdateBalanceResponse updateBalance(UUID accountId, UpdateBalanceRequest request);
}
```

**`TransactionEventPort.java`**
```java
public interface TransactionEventPort {
    void publish(Transaction transaction);
}
```

### DTOs de Dominio (records)

**`CreateTransactionRequest.java`** — `domain/port/in/`
```java
public record CreateTransactionRequest(
    UUID accountId,
    TransactionType transactionType,
    BigDecimal amount
) {}
```

**`AccountValidationResponse.java`** — `domain/port/out/`
```java
public record AccountValidationResponse(
    UUID accountId,
    String status,
    BigDecimal currentBalance,
    String accountType
) {}
```

**`UpdateBalanceRequest.java`** — `domain/port/out/`
```java
public record UpdateBalanceRequest(
    BigDecimal amount,
    String operationType
) {}
```

**`UpdateBalanceResponse.java`** — `domain/port/out/`
```java
public record UpdateBalanceResponse(
    UUID accountId,
    BigDecimal previousBalance,
    BigDecimal newBalance,
    String operationType
) {}
```

### Criterios de Aceptación
- [ ] Todas las interfaces compilar sin errores
- [ ] Ninguna interfaz tiene imports de Spring, JPA o cualquier framework
- [ ] Los records son inmutables y tienen todos los campos necesarios

---

## TASK-03-002: Caso de Uso `CreateTransactionUseCase`

### Test primero

**`CreateTransactionUseCaseImplTest.java`**
```java
@ExtendWith(MockitoExtension.class)
class CreateTransactionUseCaseImplTest {

    @Mock private TransactionRepositoryPort transactionRepository;
    @Mock private ProductValidationPort productValidationPort;
    @Mock private ProductBalancePort productBalancePort;
    @Mock private TransactionEventPort transactionEventPort;

    private CreateTransactionUseCaseImpl useCase;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        AccountExistsRule existsRule = new AccountExistsRule(productValidationPort);
        AccountActiveRule activeRule = new AccountActiveRule();
        SufficientBalanceRule balanceRule = new SufficientBalanceRule();
        existsRule.setNext(activeRule).setNext(balanceRule); // no es posible encadenar así directamente con setNext que retorna TransactionBusinessRule; ajustar según implementación

        TransactionFactory factory = new TransactionFactory(
            new ConsignacionTransactionCreator(),
            new RetiroTransactionCreator()
        );

        List<ProcessTransactionStrategy> strategies = List.of(
            new ConsignacionStrategy(productBalancePort),
            new RetiroStrategy(productBalancePort)
        );

        useCase = new CreateTransactionUseCaseImpl(
            transactionRepository,
            existsRule,
            factory,
            strategies,
            transactionEventPort
        );

        accountId = UUID.randomUUID();
    }

    // ── Happy Path: CONSIGNACION ──────────────────────────────────────────────

    @Test
    void debería_procesar_consignacion_exitosamente() {
        CreateTransactionRequest request = new CreateTransactionRequest(
            accountId, TransactionType.CONSIGNACION, new BigDecimal("200.00"));

        AccountValidationResponse validation = new AccountValidationResponse(
            accountId, "ACTIVA", new BigDecimal("500.00"), "CUENTA_AHORROS");
        UpdateBalanceResponse balanceResponse = new UpdateBalanceResponse(
            accountId, new BigDecimal("500.00"), new BigDecimal("700.00"), "CREDIT");

        when(productValidationPort.validate(accountId)).thenReturn(validation);
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(balanceResponse);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Transaction result = useCase.execute(request);

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(result.getBalanceBefore()).isEqualByComparingTo("500.00");
        assertThat(result.getBalanceAfter()).isEqualByComparingTo("700.00");
        verify(transactionEventPort).publish(any());
        verify(transactionRepository, times(2)).save(any()); // PENDING + COMPLETED
    }

    // ── Happy Path: RETIRO ────────────────────────────────────────────────────

    @Test
    void debería_procesar_retiro_exitosamente() {
        CreateTransactionRequest request = new CreateTransactionRequest(
            accountId, TransactionType.RETIRO, new BigDecimal("150.00"));

        AccountValidationResponse validation = new AccountValidationResponse(
            accountId, "ACTIVA", new BigDecimal("500.00"), "CUENTA_AHORROS");
        UpdateBalanceResponse balanceResponse = new UpdateBalanceResponse(
            accountId, new BigDecimal("500.00"), new BigDecimal("350.00"), "DEBIT");

        when(productValidationPort.validate(accountId)).thenReturn(validation);
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(balanceResponse);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Transaction result = useCase.execute(request);

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(result.getBalanceAfter()).isEqualByComparingTo("350.00");
        verify(transactionEventPort).publish(any());
    }

    // ── Error: Cuenta no existe ───────────────────────────────────────────────

    @Test
    void debería_marcar_FAILED_y_lanzar_excepción_cuando_cuenta_no_existe() {
        CreateTransactionRequest request = new CreateTransactionRequest(
            accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        when(productValidationPort.validate(accountId))
            .thenThrow(new AccountNotFoundException(accountId));
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
            .isInstanceOf(AccountNotFoundException.class);

        verify(transactionRepository, times(2)).save(argThat(t ->
            t.getStatus() == TransactionStatus.FAILED));
        verify(transactionEventPort, never()).publish(any());
    }

    // ── Error: Cuenta inactiva ────────────────────────────────────────────────

    @Test
    void debería_marcar_FAILED_cuando_cuenta_está_inactiva() {
        CreateTransactionRequest request = new CreateTransactionRequest(
            accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        AccountValidationResponse inactiva = new AccountValidationResponse(
            accountId, "INACTIVA", new BigDecimal("300.00"), "CUENTA_CORRIENTE");

        when(productValidationPort.validate(accountId)).thenReturn(inactiva);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
            .isInstanceOf(AccountInactiveException.class);

        verify(transactionEventPort, never()).publish(any());
    }

    // ── Error: Saldo insuficiente ─────────────────────────────────────────────

    @Test
    void debería_marcar_FAILED_cuando_saldo_insuficiente_en_retiro() {
        CreateTransactionRequest request = new CreateTransactionRequest(
            accountId, TransactionType.RETIRO, new BigDecimal("800.00"));

        AccountValidationResponse activa = new AccountValidationResponse(
            accountId, "ACTIVA", new BigDecimal("300.00"), "CUENTA_AHORROS");

        when(productValidationPort.validate(accountId)).thenReturn(activa);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
            .isInstanceOf(InsufficientBalanceException.class);

        verify(transactionEventPort, never()).publish(any());
    }

    // ── Error: product-service no disponible ─────────────────────────────────

    @Test
    void debería_marcar_FAILED_cuando_product_service_no_disponible() {
        CreateTransactionRequest request = new CreateTransactionRequest(
            accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        when(productValidationPort.validate(accountId))
            .thenThrow(new ProductServiceUnavailableException());
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
            .isInstanceOf(ProductServiceUnavailableException.class);

        verify(transactionEventPort, never()).publish(any());
    }

    // ── Kafka falla después de COMPLETED ─────────────────────────────────────

    @Test
    void debería_retornar_COMPLETED_aunque_kafka_falle() {
        CreateTransactionRequest request = new CreateTransactionRequest(
            accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        AccountValidationResponse validation = new AccountValidationResponse(
            accountId, "ACTIVA", new BigDecimal("500.00"), "CUENTA_AHORROS");
        UpdateBalanceResponse balanceResponse = new UpdateBalanceResponse(
            accountId, new BigDecimal("500.00"), new BigDecimal("600.00"), "CREDIT");

        when(productValidationPort.validate(accountId)).thenReturn(validation);
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(balanceResponse);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("Kafka unavailable")).when(transactionEventPort).publish(any());

        Transaction result = useCase.execute(request);

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }
}
```

### Implementación

**`CreateTransactionUseCaseImpl.java`** — `application/usecase/`
```java
@Service
@RequiredArgsConstructor
@Slf4j
public class CreateTransactionUseCaseImpl implements CreateTransactionUseCase {

    private final TransactionRepositoryPort transactionRepository;
    private final TransactionBusinessRule validationChain;
    private final TransactionFactory transactionFactory;
    private final List<ProcessTransactionStrategy> strategies;
    private final TransactionEventPort transactionEventPort;

    @Override
    public Transaction execute(CreateTransactionRequest request) {
        Transaction transaction = transactionFactory.create(
            request.transactionType(), request.accountId(), request.amount());
        transaction = transactionRepository.save(transaction);

        try {
            ValidationContext context = new ValidationContext();
            validationChain.validate(request, context);
            transaction.setBalanceBefore(context.getAccountValidationResponse().currentBalance());

            ProcessTransactionStrategy strategy = selectStrategy(request.transactionType());
            UpdateBalanceResponse balanceResponse = strategy.execute(transaction, context.getAccountValidationResponse());

            transaction.complete(
                context.getAccountValidationResponse().currentBalance(),
                balanceResponse.newBalance(),
                buildRequestPayload(balanceResponse),
                buildResponsePayload(balanceResponse)
            );
            transaction = transactionRepository.save(transaction);

            publishEvent(transaction);

        } catch (Exception e) {
            transaction.fail();
            transactionRepository.save(transaction);
            throw e;
        }

        return transaction;
    }

    private ProcessTransactionStrategy selectStrategy(TransactionType type) {
        return strategies.stream()
            .filter(s -> s.supports(type))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("No strategy for: " + type));
    }

    private void publishEvent(Transaction transaction) {
        try {
            transactionEventPort.publish(transaction);
        } catch (Exception e) {
            log.error("Failed to publish Kafka event for transactionId: {}. Error: {}",
                transaction.getId(), e.getMessage(), e);
        }
    }

    private String buildRequestPayload(UpdateBalanceResponse response) {
        return String.format("{\"amount\":%s,\"operationType\":\"%s\"}",
            response.previousBalance() != null ? response.previousBalance() : "null",
            response.operationType());
    }

    private String buildResponsePayload(UpdateBalanceResponse response) {
        return String.format("{\"accountId\":\"%s\",\"previousBalance\":%s,\"newBalance\":%s,\"operationType\":\"%s\"}",
            response.accountId(), response.previousBalance(), response.newBalance(), response.operationType());
    }
}
```

### Criterios de Aceptación
- [ ] 7 tests pasan (GREEN)
- [ ] Se hace `save()` exactamente 2 veces: una con `PENDING`, otra con `COMPLETED` o `FAILED`
- [ ] `transactionEventPort.publish()` solo se llama si el estado es `COMPLETED`
- [ ] Si Kafka falla, la transacción sigue siendo `COMPLETED` (no se revierte)
- [ ] Si cualquier paso falla, la transacción se marca `FAILED` antes de relanzar la excepción

---

## TASK-03-003: Caso de Uso `GetTransactionsByAccountUseCase`

### Test primero

**`GetTransactionsByAccountUseCaseImplTest.java`**
```java
@ExtendWith(MockitoExtension.class)
class GetTransactionsByAccountUseCaseImplTest {

    @Mock
    private TransactionRepositoryPort transactionRepository;

    @InjectMocks
    private GetTransactionsByAccountUseCaseImpl useCase;

    @Test
    void debería_retornar_lista_de_transacciones_por_cuenta() {
        UUID accountId = UUID.randomUUID();
        List<Transaction> expected = List.of(
            buildTransaction(accountId, TransactionType.CONSIGNACION, TransactionStatus.COMPLETED),
            buildTransaction(accountId, TransactionType.RETIRO, TransactionStatus.COMPLETED)
        );
        when(transactionRepository.findByAccountId(accountId)).thenReturn(expected);

        List<Transaction> result = useCase.execute(accountId);

        assertThat(result).hasSize(2);
        assertThat(result).allMatch(t -> t.getAccountId().equals(accountId));
    }

    @Test
    void debería_retornar_lista_vacía_cuando_cuenta_no_tiene_transacciones() {
        UUID accountId = UUID.randomUUID();
        when(transactionRepository.findByAccountId(accountId)).thenReturn(Collections.emptyList());

        List<Transaction> result = useCase.execute(accountId);

        assertThat(result).isEmpty();
    }
}
```

### Implementación

**`GetTransactionsByAccountUseCaseImpl.java`**
```java
@Service
@RequiredArgsConstructor
public class GetTransactionsByAccountUseCaseImpl implements GetTransactionsByAccountUseCase {

    private final TransactionRepositoryPort transactionRepository;

    @Override
    public List<Transaction> execute(UUID accountId) {
        return transactionRepository.findByAccountId(accountId);
    }
}
```

### Criterios de Aceptación
- [ ] Tests pasan (GREEN)
- [ ] Lista vacía retorna `[]`, no lanza excepción
- [ ] No se invoca a `product-service` en este caso de uso
