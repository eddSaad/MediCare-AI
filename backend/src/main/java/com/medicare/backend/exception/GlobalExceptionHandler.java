package com.medicare.backend.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/** Turns exceptions into the common {@link ErrorResponse} body. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final int UNPROCESSABLE = 422;

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus()).body(ErrorResponse.of(ex.getCode(), ex.getMessage()));
    }

    // Bean Validation annotations on request bodies (@NotNull, @Min...)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleInvalidBody(MethodArgumentNotValidException ex) {
        List<ErrorResponse.Detail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ErrorResponse.Detail(error.getField(), ruleOf(error.getCode()), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.status(UNPROCESSABLE).body(ErrorResponse.validation(details));
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ErrorResponse> handleValidation(ValidationException ex) {
        return ResponseEntity.status(UNPROCESSABLE).body(ErrorResponse.validation(ex.getDetails()));
    }

    // Malformed JSON or unknown enum value
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(ErrorResponse.of("invalid_body", "Request body is malformed or has invalid values"));
    }

    // Wrong type in a path variable or query parameter (e.g. unknown enum value)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(ErrorResponse.of("invalid_parameter", "Invalid value for " + ex.getName()));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ErrorResponse.of("not_found", "Resource not found"));
    }

    @ExceptionHandler(PredictionUnavailableException.class)
    public ResponseEntity<ErrorResponse> handlePredictionUnavailable(PredictionUnavailableException ex) {
        log.warn("Prediction unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorResponse.of("prediction_unavailable", "The prediction service is unavailable, try again later"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return ResponseEntity.internalServerError().body(ErrorResponse.of("internal_error", "Unexpected server error"));
    }

    // "NotNull" -> "not_null", to match the snake_case rule names of the model service
    private static String ruleOf(String constraint) {
        return constraint == null ? "invalid" : constraint.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase();
    }
}
