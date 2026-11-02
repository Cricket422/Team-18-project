package com.groupproject.hardwareapi.exception;

/** Someone tried to register with an email that already has an account. Sent as 409 Conflict. */
public class EmailAlreadyUsedException extends RuntimeException {
    public EmailAlreadyUsedException(String email) {
        super("An account with the email " + email + " already exists");
    }
}
