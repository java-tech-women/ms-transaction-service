package com.System.transaction.application.usecase;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.port.in.GetTransactionsByAccountUseCase;
import com.System.transaction.domain.port.out.TransactionRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GetTransactionsByAccountUseCaseImpl implements GetTransactionsByAccountUseCase {

    private final TransactionRepositoryPort transactionRepository;

    @Override
    public List<Transaction> execute(UUID accountId) {
        return transactionRepository.findByAccountId(accountId);
    }
}
