# TASK-05: Seguridad, Validación y Cobertura

| Versión | Fecha | Autor | Notas |
|---------|-------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico | Documento inicial |
| 1.1.0 | 2026-04-20 | Arquitecto / Líder Técnico | SecurityConfig ajustada a implementación real; comandos Gradle → Maven |

---

## TASK-05-001: `SecurityConfig` con `oauth2ResourceServer().jwt()`

### `SecurityConfig.java` — `infrastructure/config/`

```java
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt -> {}))
                .build();
    }
}
```

> El `jwk-set-uri` se configura vía `application.yml` (`spring.security.oauth2.resourceserver.jwt.jwk-set-uri`). Spring Boot lo inyecta automáticamente sin necesidad de un bean `JwtDecoder` explícito.

### Test

**`SecurityConfigTest.java`**
```java
@WebMvcTest(TransactionController.class)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CreateTransactionUseCase createTransactionUseCase;

    @MockBean
    private GetTransactionsByAccountUseCase getTransactionsByAccountUseCase;

    @MockBean
    private TransactionMapper transactionMapper;

    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    void debería_retornar_401_en_POST_sin_token() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"accountId\":\"3fa85f64-5717-4562-b3fc-2c963f66afa6\"," +
                     "\"transactionType\":\"CONSIGNACION\",\"amount\":100.00}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void debería_retornar_401_en_GET_sin_token() throws Exception {
        mockMvc.perform(get("/api/v1/transactions")
            .param("accountId", "3fa85f64-5717-4562-b3fc-2c963f66afa6"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void debería_permitir_acceso_a_actuator_health_sin_token() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk());
    }

    @Test
    @WithMockJwtAuth
    void debería_retornar_400_en_POST_con_token_válido_y_body_inválido() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"transactionType\":\"CONSIGNACION\",\"amount\":-50.00}"))
            .andExpect(status().isBadRequest());
    }
}
```

### Criterios de Aceptación
- [ ] Sin JWT → `401 Unauthorized` en todos los endpoints de negocio
- [ ] Con JWT válido → acceso permitido
- [ ] `/actuator/health` y `/actuator/info` → accesibles sin token
- [ ] `SessionCreationPolicy.STATELESS` — sin sesiones en servidor

---

## TASK-05-002: `GlobalExceptionHandler` con `@RestControllerAdvice`

### `GlobalExceptionHandler.java` — `infrastructure/exception/`

```java
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(AccountNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleAccountNotFound(AccountNotFoundException ex, HttpServletRequest request) {
        log.warn("Account not found: {}", ex.getMessage());
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(AccountInactiveException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorResponse handleAccountInactive(AccountInactiveException ex, HttpServletRequest request) {
        log.warn("Account inactive: {}", ex.getMessage());
        return buildError(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(InsufficientBalanceException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorResponse handleInsufficientBalance(InsufficientBalanceException ex, HttpServletRequest request) {
        log.warn("Insufficient balance: {}", ex.getMessage());
        return buildError(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(ProductServiceUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorResponse handleProductServiceUnavailable(ProductServiceUnavailableException ex, HttpServletRequest request) {
        log.error("Product service unavailable: {}", ex.getMessage());
        return buildError(HttpStatus.SERVICE_UNAVAILABLE,
            "El servicio de productos no está disponible. Intente nuevamente más tarde.",
            request.getRequestURI());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleValidationErrors(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String message = ex.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
        return buildError(HttpStatus.BAD_REQUEST, message, request.getRequestURI());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage(), request.getRequestURI());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleGenericException(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error at {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR,
            "Ocurrió un error inesperado. Por favor contacte al administrador.",
            request.getRequestURI());
    }

    private ErrorResponse buildError(HttpStatus status, String message, String path) {
        return new ErrorResponse(
            LocalDateTime.now(),
            status.value(),
            status.getReasonPhrase(),
            message,
            path
        );
    }
}
```

### Excepciones de Dominio

**`AccountNotFoundException.java`**
```java
public class AccountNotFoundException extends RuntimeException {
    public AccountNotFoundException(UUID accountId) {
        super("Cuenta no encontrada con id: " + accountId);
    }
}
```

**`AccountInactiveException.java`**
```java
public class AccountInactiveException extends RuntimeException {
    public AccountInactiveException(String currentStatus) {
        super("La cuenta no está activa. Estado actual: " + currentStatus);
    }
}
```

**`InsufficientBalanceException.java`**
```java
public class InsufficientBalanceException extends RuntimeException {
    public InsufficientBalanceException(BigDecimal available, BigDecimal requested) {
        super(String.format("Saldo insuficiente. Saldo disponible: $%s. Monto solicitado: $%s",
            available, requested));
    }
}
```

**`ProductServiceUnavailableException.java`**
```java
public class ProductServiceUnavailableException extends RuntimeException {
    public ProductServiceUnavailableException() {
        super("System-product-service no está disponible");
    }
}
```

**`ErrorResponse.java`** (record)
```java
public record ErrorResponse(
    LocalDateTime timestamp,
    int status,
    String error,
    String message,
    String path
) {}
```

### Test

**`GlobalExceptionHandlerTest.java`**
```java
@WebMvcTest(TransactionController.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CreateTransactionUseCase createTransactionUseCase;

    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    @WithMockUser
    void debería_retornar_404_cuando_cuenta_no_existe() throws Exception {
        when(createTransactionUseCase.execute(any()))
            .thenThrow(new AccountNotFoundException(UUID.randomUUID()));

        mockMvc.perform(post("/api/v1/transactions")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.error").value("Not Found"))
            .andExpect(jsonPath("$.message").exists())
            .andExpect(jsonPath("$.path").value("/api/v1/transactions"))
            .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @WithMockUser
    void debería_retornar_422_cuando_saldo_insuficiente() throws Exception {
        when(createTransactionUseCase.execute(any()))
            .thenThrow(new InsufficientBalanceException(
                new BigDecimal("100.00"), new BigDecimal("500.00")));

        mockMvc.perform(post("/api/v1/transactions")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody()))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    @WithMockUser
    void debería_retornar_503_cuando_product_service_no_disponible() throws Exception {
        when(createTransactionUseCase.execute(any()))
            .thenThrow(new ProductServiceUnavailableException());

        mockMvc.perform(post("/api/v1/transactions")
            .contentType(MediaType.APPLICATION_JSON)
            .content(validRequestBody()))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.status").value(503));
    }

    @Test
    @WithMockUser
    void debería_retornar_400_con_body_inválido() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"transactionType\":\"CONSIGNACION\",\"amount\":-10}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    private String validRequestBody() {
        return "{\"accountId\":\"3fa85f64-5717-4562-b3fc-2c963f66afa6\"," +
               "\"transactionType\":\"CONSIGNACION\",\"amount\":200.00}";
    }
}
```

### Criterios de Aceptación
- [ ] Cada excepción de dominio tiene su handler con el HTTP correcto
- [ ] Todas las respuestas de error siguen el formato `ErrorResponse` del contrato OpenAPI
- [ ] `Exception.class` genérico retorna `500` con mensaje genérico (sin stack trace al cliente)
- [ ] `MethodArgumentNotValidException` retorna los campos inválidos en el mensaje

---

## TASK-05-003: Validación de Cobertura JaCoCo ≥ 80%

### Ejecutar y verificar

```bash
# Ejecutar tests + generar reporte + verificar umbral
mvn verify

# Solo reporte sin verificar umbral
mvn test jacoco:report

# Ver reporte HTML
open target/site/jacoco/index.html
```

### Clases excluidas del cálculo de cobertura (ya configuradas en `build.gradle`)
- `infrastructure/config/**` — configuración de Spring
- `infrastructure/exception/**` — DTOs de error (records)
- `SystemTransactionServiceApplication.class` — entry point
- `**/*MapperImpl.class` — generado por MapStruct

### Checklist de cobertura por paquete objetivo

| Paquete | Cobertura objetivo | Cómo lograrlo |
|---------|-------------------|---------------|
| `domain/model/` | ≥ 90% | Tests en TASK-02-001 |
| `domain/model/factory/` | ≥ 90% | Tests en TASK-02-002 |
| `domain/model/strategy/` | ≥ 90% | Tests en TASK-02-003 |
| `domain/validation/` | ≥ 90% | Tests en TASK-02-004 |
| `application/usecase/` | ≥ 85% | Tests en TASK-03-002, TASK-03-003 |
| `infrastructure/adapter/` | ≥ 75% | Tests en TASK-04-001, TASK-04-005 |

### Criterios de Aceptación
- [x] `mvn verify` termina con `BUILD SUCCESS` — 53 tests, 0 fallos
- [x] El reporte HTML (`target/site/jacoco/index.html`) muestra cobertura ≥ 80% en las clases no excluidas
- [x] Si la cobertura baja del 80%, el build falla automáticamente (`jacoco:check` en fase `verify`)
