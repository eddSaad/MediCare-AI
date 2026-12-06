package com.medicare.backend.exception;

import lombok.Getter;

import java.util.List;

/** Validation rules that cannot be expressed with annotations (conditional fields, ranges by type). */
@Getter
public class ValidationException extends RuntimeException {

    private final List<ErrorResponse.Detail> details;

    public ValidationException(List<ErrorResponse.Detail> details) {
        super("Request validation failed");
        this.details = details;
    }

    public static ValidationException of(String field, String rule, String message) {
        return new ValidationException(List.of(new ErrorResponse.Detail(field, rule, message)));
    }
}
