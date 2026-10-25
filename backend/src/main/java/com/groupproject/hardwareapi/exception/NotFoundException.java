package com.groupproject.hardwareapi.exception;

/** Something the request names (a computer, an app) doesn't exist. Becomes a 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
