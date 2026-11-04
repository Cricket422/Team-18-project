package com.groupproject.hardwareapi.dto;

/**
 * One compatibility check on a PC build.
 *
 * @param check   e.g. "cpu_socket", "gpu_length" (the list is in BuildChecks and the README)
 * @param status  "ok", "warning" (probably works, but something to check or do), "problem" (won't work as chosen)
 *                or "cant_check" (the data doesn't say; never treated as ok)
 * @param message a sentence for the user, with the numbers that decided it
 */
public record BuildCheck(String check, String status, String message) {
}
