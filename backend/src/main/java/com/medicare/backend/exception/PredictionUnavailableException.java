package com.medicare.backend.exception;

/** The model service is down or has no deployed model. */
public class PredictionUnavailableException extends RuntimeException {

    public PredictionUnavailableException(String message) {
        super(message);
    }

    public PredictionUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
