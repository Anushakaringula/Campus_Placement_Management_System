package com.iiitbasar.placement.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import com.iiitbasar.placement.dto.ValidationErrorResponse;
import com.iiitbasar.placement.dto.ErrorResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler{

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatusException(
            ResponseStatusException ex) {

        ErrorResponse response = new ErrorResponse(
            ex.getStatusCode().value(),
            ex.getReason()
        );

        return ResponseEntity
                .status(ex.getStatusCode())
                .body(response);
    }

    /*
     * Without the two handlers below, Spring forwards these failures to /error.
     * That path requires authentication, so invalid register/login requests
     * would reach the client as an empty 401 instead of a 400.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ValidationErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex) {

        Map<String, String> errors = new LinkedHashMap<>();

        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }

        return ResponseEntity
                .badRequest()
                .body(new ValidationErrorResponse(
                    400, "Validation failed", errors
                ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException ex) {

        return ResponseEntity
                .badRequest()
                .body(new ErrorResponse(400, "Malformed request body"));
    }

    @ExceptionHandler(InvalidFieldsException.class)
    public ResponseEntity<ValidationErrorResponse> handleInvalidFields(
            InvalidFieldsException ex) {

        return ResponseEntity
                .badRequest()
                .body(new ValidationErrorResponse(
                    400, ex.getMessage(), ex.getErrors()
                ));
    }

    /*
     * Services check for duplicates first. This covers two requests passing that
     * check at the same moment, where a unique constraint rejects the second.
     * Any other constraint failure is a server bug, not a conflict.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(
            DataIntegrityViolationException ex) {

        if (DatabaseErrors.isUniqueViolation(ex)) {
            return ResponseEntity
                    .status(409)
                    .body(new ErrorResponse(
                        409, "This conflicts with an existing record"
                    ));
        }

        if (DatabaseErrors.isOverlap(ex)) {
            return ResponseEntity
                    .status(409)
                    .body(new ErrorResponse(
                        409, "This time overlaps another one in the schedule"
                    ));
        }

        log.error("Unexpected database constraint failure", ex);

        return ResponseEntity
                .internalServerError()
                .body(new ErrorResponse(500, "Something went wrong"));
    }
}
