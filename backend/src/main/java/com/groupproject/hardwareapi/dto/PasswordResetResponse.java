package com.groupproject.hardwareapi.dto;

/**
 * The temporary password an admin reset produced. It's shown only this once (only its hash is stored): pass it to
 * the user privately. They must choose a new password the next time they log in.
 */
public record PasswordResetResponse(long userId, String temporaryPassword, boolean mustChangePassword) {
}
