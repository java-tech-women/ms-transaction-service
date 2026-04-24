package com.System.transaction.application.usecase;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.model.factory.TransactionFactory;
import com.System.transaction.domain.model.strategy.ProcessTransactionStrategy;
import com.System.transaction.domain.port.in.CreateTransactionRequest;
import com.System.transaction.domain.port.in.CreateTransactionUseCase;
import com.System.transaction.domain.port.out.TransactionEventPort;
import com.System.transaction.domain.port.out.TransactionRepositoryPort;
import com.System.transaction.domain.port.out.UpdateBalanceResponse;
import com.System.transaction.domain.validation.TransactionBusinessRule;
import com.System.transaction.domain.validation.ValidationContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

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
                    balanceResponse.balance(),
                    buildRequestPayload(transaction),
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
                .orElseThrow(() -> new IllegalArgumentException("No strategy for type: " + type));
    }

    private void publishEvent(Transaction transaction) {
        try {
            transactionEventPort.publish(transaction);
        } catch (Exception e) {
            log.error("Failed to publish Kafka event for transactionId={}: {}",
                    transaction.getId(), e.getMessage(), e);
        }
    }

    private String buildRequestPayload(Transaction transaction) {
        return String.format("{\"amount\":%s,\"transactionType\":\"%s\"}",
                transaction.getAmount(), transaction.getTransactionType());
    }

    private String buildResponsePayload(UpdateBalanceResponse response) {
        return String.format(
                "{\"accountId\":\"%s\",\"accountNumber\":\"%s\",\"balance\":%s,\"updatedAt\":\"%s\"}",
                response.accountId(), response.accountNumber(), response.balance(), response.updatedAt());
    }
}
