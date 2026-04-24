package com.System.transaction.infrastructure.adapter.in.rest;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.in.CreateTransactionRequest;
import com.System.transaction.domain.port.in.CreateTransactionUseCase;
import com.System.transaction.domain.port.in.GetTransactionsByAccountUseCase;

import java.math.BigDecimal;
import com.System.transaction.infrastructure.adapter.in.rest.generated.TransactionsApi;
import com.System.transaction.infrastructure.adapter.in.rest.generated.model.CreateTransactionRequest.TransactionTypeEnum;
import com.System.transaction.infrastructure.adapter.in.rest.generated.model.TransactionResponse;
import com.System.transaction.infrastructure.mapper.TransactionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequiredArgsConstructor
public class TransactionController implements TransactionsApi {

    private final CreateTransactionUseCase createTransactionUseCase;
    private final GetTransactionsByAccountUseCase getTransactionsByAccountUseCase;
    private final TransactionMapper transactionMapper;

    @Override
    public ResponseEntity<TransactionResponse> createTransaction(
            com.System.transaction.infrastructure.adapter.in.rest.generated.model.CreateTransactionRequest requestDto) {

        CreateTransactionRequest request = new CreateTransactionRequest(
                requestDto.getAccountId(),
                toDomainType(requestDto.getTransactionType()),
                requestDto.getAmount() != null ? BigDecimal.valueOf(requestDto.getAmount()) : null
        );
        Transaction transaction = createTransactionUseCase.execute(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(transactionMapper.toResponse(transaction));
    }

    @Override
    public ResponseEntity<List<TransactionResponse>> getTransactionsByAccount(UUID accountId) {
        List<TransactionResponse> response = getTransactionsByAccountUseCase.execute(accountId)
                .stream()
                .map(transactionMapper::toResponse)
                .collect(Collectors.toList());
        return ResponseEntity.ok(response);
    }

    private TransactionType toDomainType(TransactionTypeEnum typeEnum) {
        return TransactionType.valueOf(typeEnum.getValue());
    }
}
