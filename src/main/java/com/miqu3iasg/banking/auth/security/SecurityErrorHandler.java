package com.miqu3iasg.banking.auth.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miqu3iasg.banking.auth.exception.AuthFaultCode;
import com.miqu3iasg.banking.shared.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Spring Security error handler for authentication and authorization failures.
 *
 * <p>Implements both {@link AuthenticationEntryPoint} (unauthenticated access) and {@link
 * AccessDeniedHandler} (authenticated but insufficient permissions). Returns standardized JSON
 * error responses matching {@link ErrorResponse} format with fault code, message, HTTP status, and
 * timestamp.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    /** JSON serializer for error responses. */
    private final ObjectMapper objectMapper;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException)
            throws IOException {
        handleError(response, HttpStatus.UNAUTHORIZED, AuthFaultCode.INVALID_CREDENTIALS);
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            org.springframework.security.access.AccessDeniedException accessDeniedException)
            throws IOException {
        handleError(response, HttpStatus.FORBIDDEN, AuthFaultCode.INSUFFICIENT_ROLE);
    }

    /**
     * Writes a standardized error response.
     *
     * @param response the HTTP response
     * @param status the HTTP status
     * @param faultCode the fault code for the error
     * @throws IOException if serialization fails
     */
    private void handleError(
            HttpServletResponse response, HttpStatus status, AuthFaultCode faultCode)
            throws IOException {
        ErrorResponse errorResponse =
                new ErrorResponse(
                        faultCode.getCode(),
                        faultCode.getDefaultMessage(),
                        status.value(),
                        java.time.Instant.now(),
                        null);

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), errorResponse);
    }
}
