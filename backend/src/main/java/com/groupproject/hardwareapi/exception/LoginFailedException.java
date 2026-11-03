package com.groupproject.hardwareapi.exception;

/**
 * Wrong email or password, or a closed account. Sent as 401 with one message for every case, so the response
 * doesn't reveal which emails have accounts.
 */
public class LoginFailedException extends RuntimeException {
    public LoginFailedException() {
        super("Email or password is incorrect");
    }
}
