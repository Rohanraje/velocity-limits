package com.venn.accountload.exception;

public class InvalidLoadRequestException extends RuntimeException {

    public InvalidLoadRequestException(String message) {
        super(message);
    }

    public InvalidLoadRequestException(String message, Throwable cause) {
        super(message, cause);
    }
}
