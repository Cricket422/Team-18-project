package com.groupproject.hardwareapi.exception;

/** The AI explanation service isn't set up, or didn't answer (sent as 503). The rest of the site works without it. */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }
}
