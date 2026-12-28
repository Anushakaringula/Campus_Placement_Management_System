package com.iiitbasar.placement.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import com.iiitbasar.placement.dto.ValidationErrorResponse;
import com.iiitbasar.placement.security.RequestId;
import com.iiitbasar.placement.dto.ErrorResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.util.unit.DataSize;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler{

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final DataSize maxFileSize;

    public GlobalExceptionHandler(
            @Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {

        this.maxFileSize = maxFileSize;
    }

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
     * Without the three handlers below, Spring forwards these failures to /error.
     * That path requires authentication, so invalid register/login requests
     * would reach the client as an empty 401 instead of a 400.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ValidationErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex) {

        Map<String, String> errors = new LinkedHashMap<>();

        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            // An invalid list item is reported for its list: "graduationYears[0]" becomes "graduationYears".
            errors.putIfAbsent(
                error.getField().replaceAll("\\[\\d*]", ""),
                // The default message of a query parameter of the wrong type names Java classes.
                error.isBindingFailure() ? "Invalid value" : error.getDefaultMessage()
            );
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

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleLargeUpload(
            MaxUploadSizeExceededException ex) {

        return ResponseEntity
                .status(413)
                .body(new ErrorResponse(
                    413, "The file must be " + maxFileSize.toMegabytes() + " MB or smaller"
                ));
    }

    /** An upload without a file, or one that broke off. */
    @ExceptionHandler({
        MultipartException.class,
        MissingServletRequestPartException.class
    })
    public ResponseEntity<ErrorResponse> handleInvalidUpload(Exception ex) {

        return ResponseEntity
                .badRequest()
                .body(new ErrorResponse(400, "Choose a file to upload"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedType(
            HttpMediaTypeNotSupportedException ex) {

        return ResponseEntity
                .status(415)
                .body(new ErrorResponse(415, "This kind of content is not supported here"));
    }

    /** A required query parameter is missing. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(
            MissingServletRequestParameterException ex) {

        return ResponseEntity
                .badRequest()
                .body(new ErrorResponse(400, ex.getParameterName() + " is required"));
    }

    /** An id in the address that is not a number. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleWrongType(
            MethodArgumentTypeMismatchException ex) {

        return ResponseEntity
                .badRequest()
                .body(new ErrorResponse(400, "Invalid value for " + ex.getName()));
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
     * The last two should not happen, because the application checks the same rules first. The user
     * gets a useful answer, and the log gets the details, because a check is missing somewhere.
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

        if (DatabaseErrors.isBrokenReference(ex)) {
            return ResponseEntity
                    .status(409)
                    .body(new ErrorResponse(
                        409, "A related record has changed. Reload the page and try again", RequestId.current()
                    ));
        }

        if (DatabaseErrors.isRefusedValue(ex)) {
            return ResponseEntity
                    .badRequest()
                    .body(new ErrorResponse(
                        400, "One of the values is not allowed", RequestId.current()
                    ));
        }

        return ResponseEntity
                .internalServerError()
                .body(new ErrorResponse(500, "Something went wrong", RequestId.current()));
    }

    /** A deadlock, or a lock that was not free in time. PostgreSQL has undone the whole transaction. */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleLockFailure(PessimisticLockingFailureException ex) {

        log.warn("A transaction was given up because of a lock", ex);

        return ResponseEntity
                .status(409)
                .body(new ErrorResponse(
                    409, "Somebody else changed this at the same moment. Try again", RequestId.current()
                ));
    }

    /**
     * Everything else. Spring's own exceptions, such as an unknown address or a wrong method, know their
     * status. The rest are bugs: the log gets the details and the user a plain message.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleOther(Exception ex) throws Exception {

        // Spring Security answers these itself.
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
            throw ex;
        }

        // The browser has gone away in the middle of a download, so there is nobody to answer.
        if (ex instanceof AsyncRequestNotUsableException) {
            return null;
        }

        if (ex instanceof org.springframework.web.ErrorResponse known) {
            int status = known.getStatusCode().value();
            HttpStatus name = HttpStatus.resolve(status);
            return ResponseEntity
                    .status(status)
                    .headers(known.getHeaders())
                    .body(new ErrorResponse(status, name == null ? "Request failed" : name.getReasonPhrase()));
        }

        log.error("Unexpected error", ex);

        return ResponseEntity
                .internalServerError()
                .body(new ErrorResponse(500, "Something went wrong", RequestId.current()));
    }
}
