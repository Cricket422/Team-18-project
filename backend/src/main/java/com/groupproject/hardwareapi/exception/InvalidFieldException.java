package com.groupproject.hardwareapi.exception;

/**
 * A request field broke a rule that annotations can't express (e.g. a password over BCrypt's 72-byte limit).
 * Sent as 400 in the same shape as other validation errors: {"errors": [{"field": ..., "message": ...}]}.
 */
public class InvalidFieldException extends RuntimeException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
