package com.groupproject.hardwareapi.exception;

/** The account has a temporary password set by an admin; it must be changed first (sent as 403). */
public class PasswordChangeRequiredException extends RuntimeException {

    public PasswordChangeRequiredException() {
        super("Choose a new password first (POST /api/me/password)");
    }
}
