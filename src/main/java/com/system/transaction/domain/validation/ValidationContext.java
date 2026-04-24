package com.System.transaction.domain.validation;

import com.System.transaction.domain.port.out.AccountValidationResponse;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ValidationContext {
    private AccountValidationResponse accountValidationResponse;
}
