package com.medicare.backend.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** Error body, same shape as the model service: {"error": {"code", "message", "details"}}. */
public record ErrorResponse(Body error) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Body(String code, String message, List<Detail> details) {
    }

    public record Detail(String field, String rule, String message) {
    }

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(new Body(code, message, null));
    }

    public static ErrorResponse validation(List<Detail> details) {
        return new ErrorResponse(new Body("validation_error", "Request validation failed", details));
    }
}
