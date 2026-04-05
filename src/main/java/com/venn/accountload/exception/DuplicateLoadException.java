package com.venn.accountload.exception;

public class DuplicateLoadException extends RuntimeException {

    public DuplicateLoadException(Long loadId, Long customerId) {
        super(String.format("Duplicate load attempt: loadId=%s, customerId=%s", loadId, customerId));
    }
}
