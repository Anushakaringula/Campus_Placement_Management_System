package com.iiitbasar.placement.exception;

import java.util.Map;

/** A business rule failed for specific fields. Returned as a 400 with one message per field. */
public class InvalidFieldsException extends RuntimeException {

    private final Map<String, String> errors;

    public InvalidFieldsException(String message, Map<String, String> errors) {
        super(message);
        this.errors = errors;
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
