package com.groupproject.hardwareapi.exception;

/** The caller has sent too many requests of one kind recently (sent as 429). */
public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
