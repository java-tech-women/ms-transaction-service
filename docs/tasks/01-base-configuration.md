# TASK-01: Configuración Base

| Versión | Fecha | Autor |
|---------|-------|-------|
| 1.0.0 | 2026-04-20 | Arquitecto / Líder Técnico |

---

## TASK-01-001: Setup Spring Boot + Dependencias Gradle

### Descripción
Crear el proyecto Spring Boot 3.x con todas las dependencias necesarias para el servicio.

### `build.gradle`

```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '3.2.5'
    id 'io.spring.dependency-management' version '1.1.4'
    id 'jacoco'
}

group = 'com.System'
version = '0.0.1-SNAPSHOT'
sourceCompatibility = '17'

configurations {
    compileOnly {
        extendsFrom annotationProcessor
    }
}

repositories {
    mavenCentral()
}

ext {
    set('resilience4jVersion', '2.1.0')
}

dependencies {
    // Spring Boot Core
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    implementation 'org.springframework.boot:spring-boot-starter-actuator'

    // Persistencia
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    runtimeOnly 'org.postgresql:postgresql'
    implementation 'org.liquibase:liquibase-core'

    // Seguridad
    implementation 'org.springframework.boot:spring-boot-starter-security'
    implementation 'org.springframework.boot:spring-boot-starter-oauth2-resource-server'

    // Mensajería
    implementation 'org.springframework.kafka:spring-kafka'

    // Resilience4j
    implementation "io.github.resilience4j:resilience4j-spring-boot3:${resilience4jVersion}"
    implementation "io.github.resilience4j:resilience4j-circuitbreaker:${resilience4jVersion}"

    // MapStruct
    implementation 'org.mapstruct:mapstruct:1.5.5.Final'
    annotationProcessor 'org.mapstruct:mapstruct-processor:1.5.5.Final'

    // Lombok
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok-mapstruct-binding:0.2.0'

    // Test
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
    testImplementation 'org.springframework.security:spring-security-test'
    testImplementation 'org.springframework.kafka:spring-kafka-test'
    testImplementation 'org.testcontainers:junit-jupiter'
    testImplementation 'org.testcontainers:postgresql'
    testImplementation 'org.testcontainers:kafka'
    testImplementation 'com.h2database:h2'
}

dependencyManagement {
    imports {
        mavenBom "org.testcontainers:testcontainers-bom:1.19.7"
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

// JaCoCo
jacoco {
    toolVersion = '0.8.11'
}

jacocoTestReport {
    dependsOn test
    reports {
        xml.required = true
        html.required = true
    }
    afterEvaluate {
        classDirectories.setFrom(files(classDirectories.files.collect {
            fileTree(dir: it, exclude: [
                '**/config/**',
                '**/exception/**',
                '**/SystemTransactionServiceApplication.class',
                '**/*MapperImpl.class'
            ])
        }))
    }
}

jacocoTestCoverageVerification {
    violationRules {
        rule {
            limit {
                minimum = 0.80
            }
        }
    }
}

test {
    useJUnitPlatform()
    finalizedBy jacocoTestReport
}

// Garantiza que MapStruct se procese después de Lombok
tasks.withType(JavaCompile).configureEach {
    options.compilerArgs += [
        '-Amapstruct.defaultComponentModel=spring',
        '-Amapstruct.unmappedTargetPolicy=ERROR'
    ]
}
```

### Criterios de Aceptación
- [ ] El proyecto compila sin errores: `./gradlew build`
- [ ] La clase principal `SystemTransactionServiceApplication` existe y tiene `@SpringBootApplication`
- [ ] JaCoCo está configurado con umbral mínimo del 80%

---

## TASK-01-002: Configuración Liquibase + Changelog tabla transactions

### Descripción
Configurar Liquibase como gestor de migraciones de base de datos. **Prohibido** `ddl-auto=create` o `update`.

### Archivo: `src/main/resources/db/changelog/db.changelog-master.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<databaseChangeLog
    xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
        http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-4.20.xsd">

    <include file="db/changelog/V1__create_transactions_table.sql"
             relativeToChangelogFile="false"/>

</databaseChangeLog>
```

### Archivo: `src/main/resources/db/changelog/V1__create_transactions_table.sql`

```sql
-- liquibase formatted sql

-- changeset dev:1 labels:v1 comment:Create transactions table
CREATE TABLE transactions (
    id                  UUID            NOT NULL DEFAULT gen_random_uuid(),
    account_id          UUID            NOT NULL,
    transaction_type    VARCHAR(20)     NOT NULL,
    amount              NUMERIC(19, 2)  NOT NULL,
    balance_before      NUMERIC(19, 2)  NULL,
    balance_after       NUMERIC(19, 2)  NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    request_payload     JSONB           NULL,
    response_payload    JSONB           NULL,
    timestamp           TIMESTAMPTZ     NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_transactions
        PRIMARY KEY (id),
    CONSTRAINT chk_transactions_amount_positive
        CHECK (amount > 0),
    CONSTRAINT chk_transactions_type
        CHECK (transaction_type IN ('CONSIGNACION', 'RETIRO')),
    CONSTRAINT chk_transactions_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_transactions_balance_before_non_negative
        CHECK (balance_before IS NULL OR balance_before >= 0),
    CONSTRAINT chk_transactions_balance_after_non_negative
        CHECK (balance_after IS NULL OR balance_after >= 0)
);

CREATE INDEX idx_transactions_account_id ON transactions (account_id);
CREATE INDEX idx_transactions_status ON transactions (status);
CREATE INDEX idx_transactions_timestamp ON transactions (timestamp DESC);

-- rollback DROP TABLE IF EXISTS transactions;
```

### Criterios de Aceptación
- [ ] `./gradlew bootRun` ejecuta la migración sin errores
- [ ] La tabla `transactions` existe con todos los constraints e índices definidos
- [ ] El rollback está documentado en el changelog

---

## TASK-01-003: Configuración `application.yml` y Variables de Entorno

### Archivo: `src/main/resources/application.yml`

```yaml
server:
  port: 8084

spring:
  application:
    name: System-transaction-service

  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5434/transaction_db}
    username: ${DB_USERNAME:transaction_user}
    password: ${DB_PASSWORD:transaction_pass}
    driver-class-name: org.postgresql.Driver

  jpa:
    hibernate:
      ddl-auto: validate
    show-sql: false
    properties:
      hibernate:
        dialect: org.hibernate.dialect.PostgreSQLDialect
        format_sql: true

  liquibase:
    change-log: classpath:db/changelog/db.changelog-master.xml
    enabled: true

  security:
    oauth2:
      resourceserver:
        jwt:
          jwk-set-uri: ${KEYCLOAK_JWKS_URI:http://localhost:8180/realms/System/protocol/openid-connect/certs}

  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.springframework.kafka.support.serializer.JsonSerializer
      properties:
        spring.json.add.type.headers: false
    consumer:
      group-id: System-transaction-service

resilience4j:
  circuitbreaker:
    instances:
      productValidation:
        sliding-window-size: 10
        failure-rate-threshold: 50
        wait-duration-in-open-state: 30s
        permitted-number-of-calls-in-half-open-state: 3
        register-health-indicator: true
      productBalance:
        sliding-window-size: 10
        failure-rate-threshold: 50
        wait-duration-in-open-state: 30s
        permitted-number-of-calls-in-half-open-state: 3
        register-health-indicator: true
  timelimiter:
    instances:
      productValidation:
        timeout-duration: 5s
      productBalance:
        timeout-duration: 5s

product-service:
  url: ${PRODUCT_SERVICE_URL:http://localhost:8083}

kafka:
  topics:
    transaction-completed: transaction.completed

management:
  endpoints:
    web:
      exposure:
        include: health,info,circuitbreakers
  health:
    circuitbreakers:
      enabled: true
```

### Archivo: `src/test/resources/application-test.yml`

```yaml
spring:
  datasource:
    url: jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL
    username: sa
    password:
    driver-class-name: org.h2.Driver

  jpa:
    hibernate:
      ddl-auto: create-drop

  liquibase:
    enabled: false

  security:
    oauth2:
      resourceserver:
        jwt:
          jwk-set-uri: http://localhost:9999/jwks

  kafka:
    bootstrap-servers: ${spring.embedded.kafka.brokers}

product-service:
  url: http://localhost:8089
```

### Variables de Entorno Requeridas

| Variable | Descripción | Valor por defecto (local) |
|----------|-------------|--------------------------|
| `DB_URL` | URL JDBC de transaction_db | `jdbc:postgresql://localhost:5434/transaction_db` |
| `DB_USERNAME` | Usuario de BD | `transaction_user` |
| `DB_PASSWORD` | Password de BD | `transaction_pass` |
| `KEYCLOAK_JWKS_URI` | URI del JWKS de Keycloak | `http://localhost:8180/realms/System/protocol/openid-connect/certs` |
| `KAFKA_BOOTSTRAP_SERVERS` | Servidores Kafka | `localhost:9092` |
| `PRODUCT_SERVICE_URL` | URL base de product-service | `http://localhost:8083` |

### Criterios de Aceptación
- [ ] La aplicación inicia correctamente con los valores por defecto
- [ ] `ddl-auto: validate` — la app falla si el schema no coincide con las entidades JPA
- [ ] Los Circuit Breakers aparecen en `/actuator/health`

---

## TASK-01-004: `docker-compose.yml` con PostgreSQL y Kafka

### Archivo: `docker-compose.yml`

```yaml
version: '3.8'

services:

  transaction-db:
    image: postgres:15-alpine
    container_name: transaction-db
    environment:
      POSTGRES_DB: transaction_db
      POSTGRES_USER: transaction_user
      POSTGRES_PASSWORD: transaction_pass
    ports:
      - "5434:5432"
    volumes:
      - transaction_db_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U transaction_user -d transaction_db"]
      interval: 10s
      timeout: 5s
      retries: 5
      start_period: 10s
    networks:
      - System-network

  zookeeper:
    image: confluentinc/cp-zookeeper:7.6.0
    container_name: zookeeper
    environment:
      ZOOKEEPER_CLIENT_PORT: 2181
      ZOOKEEPER_TICK_TIME: 2000
    healthcheck:
      test: ["CMD-SHELL", "echo ruok | nc localhost 2181"]
      interval: 10s
      timeout: 5s
      retries: 5
    networks:
      - System-network

  kafka:
    image: confluentinc/cp-kafka:7.6.0
    container_name: kafka
    depends_on:
      zookeeper:
        condition: service_healthy
    ports:
      - "9092:9092"
    environment:
      KAFKA_BROKER_ID: 1
      KAFKA_ZOOKEEPER_CONNECT: zookeeper:2181
      KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://localhost:9092,PLAINTEXT_INTERNAL://kafka:29092
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: PLAINTEXT:PLAINTEXT,PLAINTEXT_INTERNAL:PLAINTEXT
      KAFKA_INTER_BROKER_LISTENER_NAME: PLAINTEXT_INTERNAL
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
      KAFKA_AUTO_CREATE_TOPICS_ENABLE: 'true'
    healthcheck:
      test: ["CMD-SHELL", "kafka-topics --bootstrap-server localhost:9092 --list"]
      interval: 15s
      timeout: 10s
      retries: 5
      start_period: 20s
    networks:
      - System-network

  keycloak:
    image: quay.io/keycloak/keycloak:24.0.2
    container_name: keycloak
    command: start-dev
    environment:
      KEYCLOAK_ADMIN: admin
      KEYCLOAK_ADMIN_PASSWORD: admin
    ports:
      - "8180:8080"
    healthcheck:
      test: ["CMD-SHELL", "curl -f http://localhost:8080/health/ready || exit 1"]
      interval: 15s
      timeout: 10s
      retries: 10
      start_period: 60s
    networks:
      - System-network

  transaction-service:
    build: .
    container_name: System-transaction-service
    depends_on:
      transaction-db:
        condition: service_healthy
      kafka:
        condition: service_healthy
    ports:
      - "8084:8084"
    environment:
      DB_URL: jdbc:postgresql://transaction-db:5432/transaction_db
      DB_USERNAME: transaction_user
      DB_PASSWORD: transaction_pass
      KEYCLOAK_JWKS_URI: http://keycloak:8080/realms/System/protocol/openid-connect/certs
      KAFKA_BOOTSTRAP_SERVERS: kafka:29092
      PRODUCT_SERVICE_URL: http://System-product-service:8083
    networks:
      - System-network

volumes:
  transaction_db_data:

networks:
  System-network:
    driver: bridge
    name: System-network
```

### Criterios de Aceptación
- [ ] `docker-compose up -d` levanta todos los servicios sin errores
- [ ] `transaction-db` pasa el healthcheck antes de que inicie `transaction-service`
- [ ] `kafka` pasa el healthcheck antes de que inicie `transaction-service`
- [ ] El topic `transaction.completed` se crea automáticamente al publicar el primer evento
