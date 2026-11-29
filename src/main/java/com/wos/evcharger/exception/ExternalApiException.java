package com.wos.evcharger.exception;

public class ExternalApiException extends  RuntimeException{
    public ExternalApiException(String message){
        super(message);
    }
}