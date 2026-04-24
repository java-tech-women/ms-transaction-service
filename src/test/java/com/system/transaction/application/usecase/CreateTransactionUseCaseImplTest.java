package com.System.transaction.application.usecase;

import com.System.transaction.domain.exception.AccountInactiveException;
import com.System.transaction.domain.exception.AccountNotFoundException;
import com.System.transaction.domain.exception.InsufficientBalanceException;
import com.System.transaction.domain.exception.ProductServiceUnavailableException;
import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.AccountStatus;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.model.factory.ConsignacionTransactionCreator;
import com.System.transaction.domain.model.factory.RetiroTransactionCreator;
import com.System.transaction.domain.model.factory.TransactionFactory;
import com.System.transaction.domain.model.strategy.ConsignacionStrategy;
import com.System.transaction.domain.model.strategy.ProcessTransactionStrategy;
import com.System.transaction.domain.model.strategy.RetiroStrategy;
import com.System.transaction.domain.port.in.CreateTransactionRequest;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.ProductBalancePort;
import com.System.transaction.domain.port.out.ProductValidationPort;
import com.System.transaction.domain.port.out.TransactionEventPort;
import com.System.transaction.domain.port.out.TransactionRepositoryPort;
import com.System.transaction.domain.port.out.UpdateBalanceResponse;
import com.System.transaction.domain.validation.AccountActiveRule;
import com.System.transaction.domain.validation.AccountExistsRule;
import com.System.transaction.domain.validation.SufficientBalanceRule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreateTransactionUseCaseImplTest {

    @Mock
    private TransactionRepositoryPort transactionRepository;

    @Mock
    private ProductValidationPort productValidationPort;

    @Mock
    private ProductBalancePort productBalancePort;

    @Mock
    private TransactionEventPort transactionEventPort;

    private CreateTransactionUseCaseImpl useCase;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        AccountExistsRule existsRule = new AccountExistsRule(productValidationPort);
        AccountActiveRule activeRule = new AccountActiveRule();
        SufficientBalanceRule balanceRule = new SufficientBalanceRule();
        existsRule.setNext(activeRule).setNext(balanceRule);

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

    @Test
    void debería_procesar_consignacion_exitosamente() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.CONSIGNACION, new BigDecimal("200.00"));

        AccountValidationResponse validation = new AccountValidationResponse(
                accountId, AccountStatus.ACTIVE, new BigDecimal("500.00"), "CUENTA_AHORROS");
        UpdateBalanceResponse balanceResponse = new UpdateBalanceResponse(
                accountId, "5306076407", new BigDecimal("700.00"), "2026-04-20T22:14:52Z");

        when(productValidationPort.validate(eq(accountId), any(TransactionType.class), any(BigDecimal.class))).thenReturn(validation);
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(balanceResponse);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Transaction result = useCase.execute(request);

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(result.getBalanceBefore()).isEqualByComparingTo("500.00");
        assertThat(result.getBalanceAfter()).isEqualByComparingTo("700.00");
        verify(transactionEventPort).publish(any());
        verify(transactionRepository, times(2)).save(any());
    }

    @Test
    void debería_procesar_retiro_exitosamente() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.RETIRO, new BigDecimal("150.00"));

        AccountValidationResponse validation = new AccountValidationResponse(
                accountId, AccountStatus.ACTIVE, new BigDecimal("500.00"), "CUENTA_AHORROS");
        UpdateBalanceResponse balanceResponse = new UpdateBalanceResponse(
                accountId, "5306076407", new BigDecimal("350.00"), "2026-04-20T22:14:52Z");

        when(productValidationPort.validate(eq(accountId), any(TransactionType.class), any(BigDecimal.class))).thenReturn(validation);
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(balanceResponse);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Transaction result = useCase.execute(request);

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(result.getBalanceAfter()).isEqualByComparingTo("350.00");
        verify(transactionEventPort).publish(any());
    }

    @Test
    void debería_marcar_FAILED_y_lanzar_excepción_cuando_cuenta_no_existe() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        when(productValidationPort.validate(eq(accountId), any(TransactionType.class), any(BigDecimal.class)))
                .thenThrow(new AccountNotFoundException(accountId));
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
                .isInstanceOf(AccountNotFoundException.class);

        verify(transactionRepository, times(2)).save(argThat(t ->
                t.getStatus() == TransactionStatus.FAILED));
        verify(transactionEventPort, never()).publish(any());
    }

    @Test
    void debería_marcar_FAILED_cuando_cuenta_está_inactiva() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        AccountValidationResponse inactiva = new AccountValidationResponse(
                accountId, AccountStatus.INACTIVE, new BigDecimal("300.00"), "CUENTA_CORRIENTE");

        when(productValidationPort.validate(eq(accountId), any(TransactionType.class), any(BigDecimal.class))).thenReturn(inactiva);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
                .isInstanceOf(AccountInactiveException.class);

        verify(transactionEventPort, never()).publish(any());
    }

    @Test
    void debería_marcar_FAILED_cuando_saldo_insuficiente_en_retiro() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.RETIRO, new BigDecimal("800.00"));

        AccountValidationResponse activa = new AccountValidationResponse(
                accountId, AccountStatus.ACTIVE, new BigDecimal("300.00"), "CUENTA_AHORROS");

        when(productValidationPort.validate(eq(accountId), any(TransactionType.class), any(BigDecimal.class))).thenReturn(activa);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
                .isInstanceOf(InsufficientBalanceException.class);

        verify(transactionEventPort, never()).publish(any());
    }

    @Test
    void debería_marcar_FAILED_cuando_product_service_no_disponible() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        when(productValidationPort.validate(eq(accountId), any(TransactionType.class), any(BigDecimal.class)))
                .thenThrow(new ProductServiceUnavailableException());
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(request))
                .isInstanceOf(ProductServiceUnavailableException.class);

        verify(transactionEventPort, never()).publish(any());
    }

    @Test
    void debería_retornar_COMPLETED_aunque_kafka_falle() {
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        AccountValidationResponse validation = new AccountValidationResponse(
                accountId, AccountStatus.ACTIVE, new BigDecimal("500.00"), "CUENTA_AHORROS");
        UpdateBalanceResponse balanceResponse = new UpdateBalanceResponse(
                accountId, "5306076407", new BigDecimal("600.00"), "2026-04-20T22:14:52Z");

        when(productValidationPort.validate(eq(accountId), any(TransactionType.class), any(BigDecimal.class))).thenReturn(validation);
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(balanceResponse);
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("Kafka unavailable")).when(transactionEventPort).publish(any());

        Transaction result = useCase.execute(request);

        assertThat(result.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }
}
