package com.System.transaction.infrastructure.config;

import com.System.transaction.domain.model.factory.ConsignacionTransactionCreator;
import com.System.transaction.domain.model.factory.RetiroTransactionCreator;
import com.System.transaction.domain.model.factory.TransactionFactory;
import com.System.transaction.domain.model.strategy.ConsignacionStrategy;
import com.System.transaction.domain.model.strategy.RetiroStrategy;
import com.System.transaction.domain.port.out.ProductBalancePort;
import com.System.transaction.domain.port.out.ProductValidationPort;
import com.System.transaction.domain.validation.AccountActiveRule;
import com.System.transaction.domain.validation.AccountExistsRule;
import com.System.transaction.domain.validation.SufficientBalanceRule;
import com.System.transaction.domain.validation.TransactionBusinessRule;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class DomainConfig {

    private final ProductValidationPort productValidationPort;
    private final ProductBalancePort productBalancePort;

    @Bean
    public TransactionFactory transactionFactory() {
        return new TransactionFactory(
                new ConsignacionTransactionCreator(),
                new RetiroTransactionCreator()
        );
    }

    @Bean
    public ConsignacionStrategy consignacionStrategy() {
        return new ConsignacionStrategy(productBalancePort);
    }

    @Bean
    public RetiroStrategy retiroStrategy() {
        return new RetiroStrategy(productBalancePort);
    }

    @Bean
    public TransactionBusinessRule validationChain() {
        AccountExistsRule existsRule = new AccountExistsRule(productValidationPort);
        AccountActiveRule activeRule = new AccountActiveRule();
        SufficientBalanceRule balanceRule = new SufficientBalanceRule();
        existsRule.setNext(activeRule).setNext(balanceRule);
        return existsRule;
    }
}
