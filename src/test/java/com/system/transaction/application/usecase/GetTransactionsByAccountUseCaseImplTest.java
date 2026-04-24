package com.System.transaction.application.usecase;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.out.TransactionRepositoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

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

    private Transaction buildTransaction(UUID accountId, TransactionType type, TransactionStatus status) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(accountId)
                .transactionType(type)
                .amount(new BigDecimal("100.00"))
                .status(status)
                .timestamp(LocalDateTime.now())
                .build();
    }
}
