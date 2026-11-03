package com.groupproject.hardwareapi.exception;

/** Another hardware submission already uses this model name (sent as 409). */
public class DuplicateModelException extends RuntimeException {

    public DuplicateModelException(String model) {
        super("Another hardware submission already uses the model name '" + model + "'");
    }
}
