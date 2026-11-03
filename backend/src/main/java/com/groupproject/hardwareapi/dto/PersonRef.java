package com.groupproject.hardwareapi.dto;

/**
 * Who someone is, as shown to admins. For feedback sent while logged out, userId and displayName are null and
 * email is the contact email they left (if any).
 */
public record PersonRef(Long userId, String displayName, String email) {
}
