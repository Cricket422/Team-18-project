package com.groupproject.hardwareapi.exception;

/** The request is valid but clashes with the current state, e.g. suspending your own account (sent as 409). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
