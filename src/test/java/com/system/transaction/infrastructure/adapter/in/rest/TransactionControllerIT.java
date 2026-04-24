package com.System.transaction.infrastructure.adapter.in.rest;

import com.System.transaction.domain.exception.AccountNotFoundException;
import com.System.transaction.domain.exception.AccountInactiveException;
import com.System.transaction.domain.exception.InsufficientBalanceException;
import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.in.CreateTransactionUseCase;
import com.System.transaction.domain.port.in.GetTransactionsByAccountUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TransactionControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CreateTransactionUseCase createTransactionUseCase;

    @MockBean
    private GetTransactionsByAccountUseCase getTransactionsByAccountUseCase;

    private static final UUID ACCOUNT_ID = UUID.fromString("3fa85f64-5717-4562-b3fc-2c963f66afa6");

    @Test
    @WithMockUser
    void debería_retornar_201_en_consignacion_exitosa() throws Exception {
        Transaction completed = buildCompletedTransaction(ACCOUNT_ID, TransactionType.CONSIGNACION);
        when(createTransactionUseCase.execute(any())).thenReturn(completed);

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                                  "transactionType": "CONSIGNACION",
                                  "amount": 200.00
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.accountId").value(ACCOUNT_ID.toString()));
    }

    @Test
    @WithMockUser
    void debería_retornar_400_cuando_amount_es_cero() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                                  "transactionType": "CONSIGNACION",
                                  "amount": 0
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void debería_retornar_401_sin_token() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                                  "transactionType": "CONSIGNACION",
                                  "amount": 100.00
                                }
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void debería_retornar_200_con_lista_de_transacciones() throws Exception {
        List<Transaction> transactions = List.of(
                buildCompletedTransaction(ACCOUNT_ID, TransactionType.CONSIGNACION),
                buildCompletedTransaction(ACCOUNT_ID, TransactionType.RETIRO)
        );
        when(getTransactionsByAccountUseCase.execute(ACCOUNT_ID)).thenReturn(transactions);

        mockMvc.perform(get("/api/v1/transactions")
                        .param("accountId", ACCOUNT_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @WithMockUser
    void debería_retornar_404_cuando_cuenta_no_existe() throws Exception {
        when(createTransactionUseCase.execute(any()))
                .thenThrow(new AccountNotFoundException(ACCOUNT_ID));

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                                  "transactionType": "CONSIGNACION",
                                  "amount": 100.00
                                }
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    void debería_retornar_422_cuando_cuenta_inactiva() throws Exception {
        when(createTransactionUseCase.execute(any()))
                .thenThrow(new AccountInactiveException("INACTIVA"));

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                                  "transactionType": "CONSIGNACION",
                                  "amount": 100.00
                                }
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @WithMockUser
    void debería_retornar_422_cuando_saldo_insuficiente() throws Exception {
        when(createTransactionUseCase.execute(any()))
                .thenThrow(new InsufficientBalanceException(
                        new BigDecimal("100.00"), new BigDecimal("500.00")));

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                                  "transactionType": "RETIRO",
                                  "amount": 500.00
                                }
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    private Transaction buildCompletedTransaction(UUID accountId, TransactionType type) {
        Transaction t = Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(accountId)
                .transactionType(type)
                .amount(new BigDecimal("200.00"))
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();
        t.complete(new BigDecimal("500.00"), new BigDecimal("700.00"),
                "{\"amount\":200.00}", "{\"newBalance\":700.00}");
        return t;
    }
}
