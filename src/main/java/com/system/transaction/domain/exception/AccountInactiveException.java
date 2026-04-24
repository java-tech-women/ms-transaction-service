package com.System.transaction.domain.exception;

public class AccountInactiveException extends RuntimeException {

    public AccountInactiveException(String currentStatus) {
        super("La cuenta no está activa. Estado actual: " + currentStatus);
    }
}
