package com.wos.evcharger.exception;

public class InvalidClientIdException extends RuntimeException {
    public InvalidClientIdException(String message) {
        super(message);
    }
}
