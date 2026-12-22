package com.miqu3iasg.banking.shared.exception;

import com.miqu3iasg.banking.shared.exception.metrics.ErrorMetrics;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;

/**
 * Translates uncaught exceptions into the {@link ErrorResponse} body returned to clients and
 * records one metric per handled failure through {@link ErrorMetrics}.
 *
 * <p>Mapping: a {@link BusinessException} keeps the HTTP status declared by its {@link FaultCode};
 * bean-validation and method-validation failures return {@code 422 VALIDATION_ERROR} with one
 * message per field; a missing required header returns {@code 400 MISSING_HEADER}; a query or path
 * parameter with an invalid value returns {@code 400 INVALID_PARAMETER}; unreadable request bodies
 * return {@code 400 MALFORMED_REQUEST}; unmatched routes return {@code 404 ROUTE_NOT_FOUND};
 * unsupported methods return {@code 405 METHOD_NOT_ALLOWED}; the known infrastructure exceptions
 * and any remaining {@link Exception} return {@code 500 INTERNAL_ERROR}.
 *
 * <p>Business, validation, unreadable-body, infrastructure and unexpected failures are logged and
 * counted; the 404 and 405 handlers are silent and do not increment metrics.
 */
@Slf4j
@RequiredArgsConstructor
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Records one counter per handled failure; not called by the 404 and 405 handlers. */
    private final ErrorMetrics errorMetrics;

    /**
     * Maps a business exception to its declared status, reusing the exception's own code, message,
     * timestamp and context.
     *
     * <p>Logged at {@code WARN} because these are expected domain rejections, not defects.
     *
     * @param ex the business exception raised by a service
     * @return the response with the status from {@link BusinessException#getHttpStatus()}
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException ex) {
        log.warn("Business exception [{}]: {}", ex.getErrorCode(), ex.getMessage());

        errorMetrics.recordError(ex, ex.getHttpStatus());

        return ResponseEntity.status(ex.getHttpStatus()).body(ErrorResponse.from(ex));
    }

    /**
     * Maps bean-validation failures to {@code 422 VALIDATION_ERROR}.
     *
     * <p>Collects one entry per invalid field: the field name mapped to its first default message,
     * or {@code "invalid value"} when the constraint defines none. Duplicate entries for the same
     * field keep the first message seen.
     *
     * @param ex the validation failure raised by Spring MVC
     * @return the response carrying the per-field messages in the context map
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            MethodArgumentNotValidException ex) {
        Map<String, Object> fieldErrors =
                ex.getBindingResult().getFieldErrors().stream()
                        .collect(
                                Collectors.toMap(
                                        FieldError::getField,
                                        error ->
                                                error.getDefaultMessage() != null
                                                        ? error.getDefaultMessage()
                                                        : "invalid value",
                                        (existing, duplicate) -> existing));

        log.warn("Validation failed for {} field(s): {}", fieldErrors.size(), fieldErrors.keySet());

        errorMetrics.recordError(ex, HttpStatus.UNPROCESSABLE_ENTITY.value());

        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(
                        ErrorResponse.of(
                                "VALIDATION_ERROR",
                                "One or more fields failed validation",
                                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                                fieldErrors));
    }

    /**
     * Maps a query or path parameter that cannot be converted to its declared type to {@code 400
     * INVALID_PARAMETER}.
     *
     * @param ex the binding failure naming the parameter and rejected value
     * @return the response naming the invalid parameter without echoing the value
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex) {
        log.warn("Invalid value for request parameter '{}'", ex.getName());

        errorMetrics.recordError(ex, HttpStatus.BAD_REQUEST.value());

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(
                        ErrorResponse.of(
                                "INVALID_PARAMETER",
                                "Request parameter '%s' has an invalid value"
                                        .formatted(ex.getName()),
                                HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * Maps a missing required request header to {@code 400 MISSING_HEADER}.
     *
     * @param ex the binding failure raised when a required header is absent
     * @return the response naming the missing header
     */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ErrorResponse> handleMissingRequestHeader(
            MissingRequestHeaderException ex) {
        log.warn("Missing required request header: {}", ex.getHeaderName());

        errorMetrics.recordError(ex, HttpStatus.BAD_REQUEST.value());

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(
                        ErrorResponse.of(
                                "MISSING_HEADER",
                                "Required request header '%s' is missing"
                                        .formatted(ex.getHeaderName()),
                                HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * Maps controller method-parameter validation failures to {@code 422 VALIDATION_ERROR}.
     *
     * <p>Collects one entry per invalid parameter, using the parameter name as key and its first
     * default message as value.
     *
     * @param ex the validation failure raised by Spring MVC for controller parameters
     * @return the response carrying the per-parameter messages in the context map
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidationException(
            HandlerMethodValidationException ex) {
        Map<String, Object> parameterErrors = new LinkedHashMap<>();

        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            String name = result.getMethodParameter().getParameterName();
            if (name == null) {
                name = "parameter" + result.getMethodParameter().getParameterIndex();
            }
            String message =
                    result.getResolvableErrors().stream()
                            .map(MessageSourceResolvable::getDefaultMessage)
                            .filter(Objects::nonNull)
                            .findFirst()
                            .orElse("invalid value");
            parameterErrors.putIfAbsent(name, message);
        }

        log.warn(
                "Method validation failed for {} parameter(s): {}",
                parameterErrors.size(),
                parameterErrors.keySet());

        errorMetrics.recordError(ex, HttpStatus.UNPROCESSABLE_ENTITY.value());

        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(
                        ErrorResponse.of(
                                "VALIDATION_ERROR",
                                "One or more fields failed validation",
                                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                                parameterErrors));
    }

    /**
     * Maps Jakarta validation constraint violations to {@code 422 VALIDATION_ERROR}.
     *
     * @param ex the constraint violation raised outside bean-validation binding
     * @return the response carrying one message per violated property
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolationException(
            ConstraintViolationException ex) {
        Map<String, Object> violations = new LinkedHashMap<>();

        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            violations.putIfAbsent(
                    violation.getPropertyPath().toString(), violation.getMessage());
        }

        log.warn("Constraint violation on {} property(ies): {}", violations.size(), violations);

        errorMetrics.recordError(ex, HttpStatus.UNPROCESSABLE_ENTITY.value());

        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(
                        ErrorResponse.of(
                                "VALIDATION_ERROR",
                                "One or more fields failed validation",
                                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                                violations));
    }

    /**
     * Maps a missing or unparseable request body to {@code 400 MALFORMED_REQUEST}.
     *
     * @param ex the message-conversion failure raised by Spring MVC
     * @return the response with a generic message; parser details are not exposed to the client
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableMessage(
            HttpMessageNotReadableException ex) {
        log.warn("Unreadable HTTP message: {}", ex.getMessage());

        errorMetrics.recordError(ex, HttpStatus.BAD_REQUEST.value());

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(
                        ErrorResponse.of(
                                "MALFORMED_REQUEST",
                                "Request body is missing or cannot be parsed",
                                HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * Maps a request that matched no handler to {@code 404 ROUTE_NOT_FOUND}.
     *
     * <p>Silent by design: it neither logs nor increments error metrics.
     *
     * @param ex the exception raised when no handler matches the request
     * @return the response naming the requested URL
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NoHandlerFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(
                        ErrorResponse.of(
                                "ROUTE_NOT_FOUND",
                                "The requested route does not exist: " + ex.getRequestURL(),
                                HttpStatus.NOT_FOUND.value()));
    }

    /**
     * Maps an unsupported HTTP method to {@code 405 METHOD_NOT_ALLOWED}.
     *
     * <p>Silent by design: it neither logs nor increments error metrics.
     *
     * @param ex the exception raised when the endpoint does not support the request method
     * @return the response naming the rejected method
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(
                        ErrorResponse.of(
                                "METHOD_NOT_ALLOWED",
                                "HTTP method '%s' is not supported for this endpoint"
                                        .formatted(ex.getMethod()),
                                HttpStatus.METHOD_NOT_ALLOWED.value()));
    }

    /**
     * Maps known infrastructure failures to {@code 500 INTERNAL_ERROR}.
     *
     * <p>Covers {@link AccountNumberGenerationException}, {@link IdempotencyCacheCorruptException}
     * and {@link PurgeInterruptedException}. These are not business exceptions, so the client
     * receives a generic message; the stack trace is logged at {@code ERROR} and the failure is
     * tagged {@code infrastructure} in metrics.
     *
     * @param ex the infrastructure exception
     * @return the response with a generic support message
     */
    @ExceptionHandler({
        AccountNumberGenerationException.class,
        IdempotencyCacheCorruptException.class,
        PurgeInterruptedException.class
    })
    public ResponseEntity<ErrorResponse> handleInfrastructureException(RuntimeException ex) {
        log.error(
                "Infrastructure failure [{}]: {}",
                ex.getClass().getSimpleName(),
                ex.getMessage(),
                ex);

        errorMetrics.recordError(ex, HttpStatus.INTERNAL_SERVER_ERROR.value());

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(
                        ErrorResponse.of(
                                "INTERNAL_ERROR",
                                "An internal system error occurred. Please contact support.",
                                HttpStatus.INTERNAL_SERVER_ERROR.value()));
    }

    /**
     * Fallback for any exception not matched by a more specific handler.
     *
     * <p>Returns {@code 500 INTERNAL_ERROR} with a generic message, logs the stack trace at {@code
     * ERROR}, and tags the metric {@code unexpected}. Because this handler matches every {@link
     * Exception}, any new handler must be more specific to take effect.
     *
     * @param ex the unhandled exception
     * @return the response with a generic message
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpectedException(Exception ex) {
        log.error("Unhandled exception [{}]: {}", ex.getClass().getName(), ex.getMessage(), ex);

        errorMetrics.recordError(ex, HttpStatus.INTERNAL_SERVER_ERROR.value());

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(
                        ErrorResponse.of(
                                "INTERNAL_ERROR",
                                "An unexpected error occurred.",
                                HttpStatus.INTERNAL_SERVER_ERROR.value()));
    }
}
