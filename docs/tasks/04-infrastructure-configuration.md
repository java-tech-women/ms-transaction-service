# TASK-04: Capa de Infraestructura

| Versión | Fecha | Autor |
|---------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico |

---

## TASK-04-001: JPA Entity + Repository + Adapter

### `TransactionJpaEntity.java` — `infrastructure/adapter/out/persistence/`

```java
@Entity
@Table(name = "transactions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TransactionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 20)
    private TransactionType transactionType;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_before", precision = 19, scale = 2)
    private BigDecimal balanceBefore;

    @Column(name = "balance_after", precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TransactionStatus status;

    @Column(name = "request_payload", columnDefinition = "jsonb")
    private String requestPayload;

    @Column(name = "response_payload", columnDefinition = "jsonb")
    private String responsePayload;

    @Column(name = "timestamp", nullable = false)
    private LocalDateTime timestamp;
}
```

### `TransactionJpaRepository.java`

```java
public interface TransactionJpaRepository extends JpaRepository<TransactionJpaEntity, UUID> {
    List<TransactionJpaEntity> findByAccountIdOrderByTimestampDesc(UUID accountId);
}
```

### `TransactionJpaAdapter.java`

```java
@Repository
@RequiredArgsConstructor
public class TransactionJpaAdapter implements TransactionRepositoryPort {

    private final TransactionJpaRepository jpaRepository;
    private final TransactionMapper mapper;

    @Override
    public Transaction save(Transaction transaction) {
        TransactionJpaEntity entity = mapper.toEntity(transaction);
        TransactionJpaEntity saved = jpaRepository.save(entity);
        return mapper.toDomain(saved);
    }

    @Override
    public Optional<Transaction> findById(UUID id) {
        return jpaRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<Transaction> findByAccountId(UUID accountId) {
        return jpaRepository.findByAccountIdOrderByTimestampDesc(accountId)
            .stream()
            .map(mapper::toDomain)
            .collect(Collectors.toList());
    }
}
```

### Test de Integración

**`TransactionJpaAdapterIT.java`**
```java
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class TransactionJpaAdapterIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
        .withDatabaseName("transaction_db_test")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private TransactionJpaRepository jpaRepository;

    @Autowired
    private TransactionMapper mapper;

    private TransactionJpaAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new TransactionJpaAdapter(jpaRepository, mapper);
    }

    @Test
    void debería_guardar_y_recuperar_transaction_por_id() {
        Transaction transaction = buildPendingTransaction();
        Transaction saved = adapter.save(transaction);

        Optional<Transaction> found = adapter.findById(saved.getId());

        assertThat(found).isPresent();
        assertThat(found.get().getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(found.get().getAmount()).isEqualByComparingTo("200.00");
    }

    @Test
    void debería_retornar_lista_ordenada_por_timestamp_desc() {
        UUID accountId = UUID.randomUUID();
        adapter.save(buildTransactionForAccount(accountId, LocalDateTime.now().minusHours(2)));
        adapter.save(buildTransactionForAccount(accountId, LocalDateTime.now().minusHours(1)));
        adapter.save(buildTransactionForAccount(accountId, LocalDateTime.now()));

        List<Transaction> result = adapter.findByAccountId(accountId);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).getTimestamp())
            .isAfterOrEqualTo(result.get(1).getTimestamp());
    }

    @Test
    void debería_retornar_lista_vacía_para_cuenta_sin_transacciones() {
        List<Transaction> result = adapter.findByAccountId(UUID.randomUUID());
        assertThat(result).isEmpty();
    }
}
```

### Criterios de Aceptación
- [ ] Tests de integración pasan con Testcontainers PostgreSQL
- [ ] `findByAccountId` retorna ordenado por `timestamp DESC`
- [ ] Los campos `JSONB` (`requestPayload`, `responsePayload`) se persisten como String

---

## TASK-04-002: MapStruct `TransactionMapper`

### `TransactionMapper.java` — `infrastructure/mapper/`

```java
@Mapper(componentModel = "spring")
public interface TransactionMapper {

    @Mapping(target = "id", source = "id")
    TransactionJpaEntity toEntity(Transaction transaction);

    @Mapping(target = "id", source = "id")
    Transaction toDomain(TransactionJpaEntity entity);

    TransactionResponse toResponse(Transaction transaction);
}
```

> **Nota:** MapStruct generará automáticamente la implementación. Si hay campos de nombre diferente entre dominio y entidad JPA, usa `@Mapping(source = "...", target = "...")` explícitamente.

### Test

**`TransactionMapperTest.java`**
```java
@ExtendWith(SpringExtension.class)
@SpringBootTest(classes = {TransactionMapperImpl.class})
class TransactionMapperTest {

    @Autowired
    private TransactionMapper mapper;

    @Test
    void debería_mapear_domain_a_entity_y_viceversa() {
        Transaction domain = buildCompletedTransaction();

        TransactionJpaEntity entity = mapper.toEntity(domain);
        Transaction restored = mapper.toDomain(entity);

        assertThat(restored.getId()).isEqualTo(domain.getId());
        assertThat(restored.getStatus()).isEqualTo(domain.getStatus());
        assertThat(restored.getBalanceAfter()).isEqualByComparingTo(domain.getBalanceAfter());
    }

    @Test
    void debería_mapear_domain_a_response_dto() {
        Transaction domain = buildCompletedTransaction();

        TransactionResponse response = mapper.toResponse(domain);

        assertThat(response.id()).isEqualTo(domain.getId());
        assertThat(response.status()).isEqualTo(domain.getStatus().name());
        assertThat(response.balanceAfter()).isEqualByComparingTo(domain.getBalanceAfter());
    }
}
```

### Criterios de Aceptación
- [ ] Tests pasan (GREEN)
- [ ] Ningún mapeo manual en el código. Solo MapStruct.
- [ ] `@Mapper(componentModel = "spring")` para inyección por Spring

---

## TASK-04-003: `ProductServiceClient` + Circuit Breaker Resilience4j

### `ProductServiceClient.java` — `infrastructure/adapter/out/rest/`

```java
@Component
@RequiredArgsConstructor
@Slf4j
public class ProductServiceClient implements ProductValidationPort, ProductBalancePort {

    private final RestClient restClient;

    @Override
    @CircuitBreaker(name = "productValidation", fallbackMethod = "validationFallback")
    public AccountValidationResponse validate(UUID accountId) {
        return restClient.get()
            .uri("/api/v1/products/{accountId}/validation", accountId)
            .retrieve()
            .onStatus(HttpStatusCode::is4xxClientError, (request, response) -> {
                if (response.getStatusCode() == HttpStatus.NOT_FOUND) {
                    throw new AccountNotFoundException(accountId);
                }
                throw new RuntimeException("Client error: " + response.getStatusCode());
            })
            .body(AccountValidationResponse.class);
    }

    @Override
    @CircuitBreaker(name = "productBalance", fallbackMethod = "balanceFallback")
    public UpdateBalanceResponse updateBalance(UUID accountId, UpdateBalanceRequest request) {
        return restClient.post()
            .uri("/api/v1/products/{accountId}/balance", accountId)
            .body(request)
            .retrieve()
            .onStatus(HttpStatusCode::is4xxClientError, (req, response) -> {
                throw new RuntimeException("Balance update error: " + response.getStatusCode());
            })
            .body(UpdateBalanceResponse.class);
    }

    private AccountValidationResponse validationFallback(UUID accountId, Exception e) {
        log.error("Circuit breaker OPEN for productValidation. accountId: {}. Error: {}", accountId, e.getMessage());
        throw new ProductServiceUnavailableException();
    }

    private UpdateBalanceResponse balanceFallback(UUID accountId, UpdateBalanceRequest request, Exception e) {
        log.error("Circuit breaker OPEN for productBalance. accountId: {}. Error: {}", accountId, e.getMessage());
        throw new ProductServiceUnavailableException();
    }
}
```

### `RestClientConfig.java` — `infrastructure/config/`

```java
@Configuration
public class RestClientConfig {

    @Value("${product-service.url}")
    private String productServiceUrl;

    @Bean
    public RestClient productRestClient(RestClient.Builder builder) {
        return builder
            .baseUrl(productServiceUrl)
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
            .requestFactory(clientHttpRequestFactory())
            .build();
    }

    private ClientHttpRequestFactory clientHttpRequestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return factory;
    }
}
```

### Test

**`ProductServiceClientTest.java`**
```java
@ExtendWith(MockitoExtension.class)
class ProductServiceClientTest {

    // Test con WireMock o MockRestServiceServer para simular product-service
    // Verificar:
    // 1. Llamada a GET /api/v1/products/{id}/validation
    // 2. Mapeo correcto de AccountValidationResponse
    // 3. AccountNotFoundException cuando product-service retorna 404
    // 4. ProductServiceUnavailableException cuando Circuit Breaker está abierto

    @Test
    void debería_lanzar_AccountNotFoundException_cuando_product_service_retorna_404() {
        // Implementar con MockRestServiceServer o WireMock
    }
}
```

### Criterios de Aceptación
- [ ] `@CircuitBreaker` aplicado a ambos métodos con nombres distintos
- [ ] El fallback lanza `ProductServiceUnavailableException`
- [ ] Timeout de 5s configurado en `RestClient`
- [ ] `AccountNotFoundException` propagada correctamente desde el 404 de product-service

---

## TASK-04-004: `KafkaTransactionEventPublisher`

### `TransactionCompletedEvent.java` — `infrastructure/adapter/out/messaging/dto/`

```java
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionCompletedEvent {
    private UUID transactionId;
    private UUID accountId;
    private String transactionType;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private String timestamp;
}
```

### `KafkaTransactionEventPublisher.java` — `infrastructure/adapter/out/messaging/`

```java
@Component
@RequiredArgsConstructor
@Slf4j
public class KafkaTransactionEventPublisher implements TransactionEventPort {

    private final KafkaTemplate<String, TransactionCompletedEvent> kafkaTemplate;

    @Value("${kafka.topics.transaction-completed}")
    private String topic;

    @Override
    public void publish(Transaction transaction) {
        TransactionCompletedEvent event = TransactionCompletedEvent.builder()
            .transactionId(transaction.getId())
            .accountId(transaction.getAccountId())
            .transactionType(transaction.getTransactionType().name())
            .amount(transaction.getAmount())
            .balanceAfter(transaction.getBalanceAfter())
            .timestamp(transaction.getTimestamp().toString())
            .build();

        kafkaTemplate.send(topic, transaction.getId().toString(), event)
            .whenComplete((result, ex) -> {
                if (ex != null) {
                    log.error("Failed to publish event for transactionId: {}. Error: {}",
                        transaction.getId(), ex.getMessage(), ex);
                    throw new RuntimeException("Kafka publish failed", ex);
                }
                log.info("Event published for transactionId: {} to topic: {}",
                    transaction.getId(), topic);
            });
    }
}
```

### `KafkaProducerConfig.java` — `infrastructure/config/`

```java
@Configuration
public class KafkaProducerConfig {

    @Bean
    public ProducerFactory<String, TransactionCompletedEvent> producerFactory(
            KafkaProperties kafkaProperties) {
        Map<String, Object> config = new HashMap<>(kafkaProperties.buildProducerProperties());
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        config.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    public KafkaTemplate<String, TransactionCompletedEvent> kafkaTemplate(
            ProducerFactory<String, TransactionCompletedEvent> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }
}
```

### Criterios de Aceptación
- [ ] El evento incluye: `transactionId`, `accountId`, `transactionType`, `amount`, `balanceAfter`, `timestamp`
- [ ] La key del mensaje Kafka es el `transactionId` (garantiza orden por transacción)
- [ ] Los fallos de Kafka se loguean como `ERROR` y no interrumpen el flujo principal

---

## TASK-04-005: REST Controller + DTOs

### DTOs — `infrastructure/adapter/in/rest/dto/`

**`CreateTransactionRequestDto.java`**
```java
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class CreateTransactionRequestDto {

    @NotNull(message = "accountId es requerido")
    private UUID accountId;

    @NotNull(message = "transactionType es requerido")
    private TransactionType transactionType;

    @NotNull(message = "amount es requerido")
    @DecimalMin(value = "0.0", inclusive = false, message = "amount debe ser mayor a 0")
    @Digits(integer = 17, fraction = 2, message = "amount máximo 17 enteros y 2 decimales")
    private BigDecimal amount;
}
```

**`TransactionResponse.java`**
```java
public record TransactionResponse(
    UUID id,
    UUID accountId,
    String transactionType,
    BigDecimal amount,
    BigDecimal balanceBefore,
    BigDecimal balanceAfter,
    String status,
    Object requestPayload,
    Object responsePayload,
    String timestamp
) {}
```

### `TransactionController.java`

```java
@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final CreateTransactionUseCase createTransactionUseCase;
    private final GetTransactionsByAccountUseCase getTransactionsByAccountUseCase;
    private final TransactionMapper transactionMapper;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse createTransaction(
            @Valid @RequestBody CreateTransactionRequestDto requestDto) {
        CreateTransactionRequest request = new CreateTransactionRequest(
            requestDto.getAccountId(),
            requestDto.getTransactionType(),
            requestDto.getAmount()
        );
        Transaction transaction = createTransactionUseCase.execute(request);
        return transactionMapper.toResponse(transaction);
    }

    @GetMapping
    public List<TransactionResponse> getTransactionsByAccount(
            @RequestParam @NotNull UUID accountId) {
        return getTransactionsByAccountUseCase.execute(accountId)
            .stream()
            .map(transactionMapper::toResponse)
            .collect(Collectors.toList());
    }
}
```

### Test de Integración

**`TransactionControllerIT.java`**
```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TransactionControllerIT {

    @Autowired
    private TestRestTemplate restTemplate;

    @MockBean
    private CreateTransactionUseCase createTransactionUseCase;

    @MockBean
    private GetTransactionsByAccountUseCase getTransactionsByAccountUseCase;

    @Test
    @WithMockUser
    void debería_retornar_201_en_consignacion_exitosa() {
        // Setup mocks + llamada HTTP
        // Verificar: status 201, body con todos los campos esperados
    }

    @Test
    void debería_retornar_400_cuando_amount_es_cero() {
        // Verificar validación @Valid
    }

    @Test
    void debería_retornar_401_sin_token() {
        // Verificar seguridad
    }
}
```

### Criterios de Aceptación
- [ ] `POST /api/v1/transactions` retorna `201 Created` con body completo
- [ ] `GET /api/v1/transactions?accountId=` retorna `200 OK` con lista
- [ ] `amount = 0` retorna `400 Bad Request`
- [ ] Sin token JWT retorna `401 Unauthorized`
- [ ] `accountId` null en query param retorna `400 Bad Request`
