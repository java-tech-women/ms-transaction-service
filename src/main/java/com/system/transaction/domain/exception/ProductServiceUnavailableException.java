package com.System.transaction.domain.exception;

public class ProductServiceUnavailableException extends RuntimeException {

    public ProductServiceUnavailableException() {
        super("El servicio de productos no está disponible en este momento");
    }

    public ProductServiceUnavailableException(String message) {
        super(message);
    }
}
