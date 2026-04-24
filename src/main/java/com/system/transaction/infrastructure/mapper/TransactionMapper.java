package com.System.transaction.infrastructure.mapper;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.infrastructure.adapter.in.rest.generated.model.TransactionResponse;
import com.System.transaction.infrastructure.adapter.out.persistence.TransactionJpaEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Mapper(componentModel = "spring")
public interface TransactionMapper {

    TransactionJpaEntity toEntity(Transaction transaction);

    Transaction toDomain(TransactionJpaEntity entity);

    @Mapping(target = "requestPayload", ignore = true)
    @Mapping(target = "responsePayload", ignore = true)
    TransactionResponse toResponse(Transaction transaction);

    default OffsetDateTime map(LocalDateTime ldt) {
        return ldt == null ? null : ldt.atOffset(ZoneOffset.UTC);
    }

    default TransactionResponse.TransactionTypeEnum map(TransactionType type) {
        return type == null ? null : TransactionResponse.TransactionTypeEnum.fromValue(type.name());
    }

    default TransactionResponse.StatusEnum map(TransactionStatus status) {
        return status == null ? null : TransactionResponse.StatusEnum.fromValue(status.name());
    }
}
