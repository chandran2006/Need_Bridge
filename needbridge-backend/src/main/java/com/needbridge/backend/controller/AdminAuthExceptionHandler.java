package com.needbridge.backend.controller;

import com.needbridge.backend.security.AdminAuthException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Turns administrator authentication failures into a small JSON error body.
 * No secret, password or stack trace is returned to the caller.
 */
@RestControllerAdvice
public class AdminAuthExceptionHandler {

    @ExceptionHandler(AdminAuthException.class)
    public ResponseEntity<?> handleAdminAuthException(AdminAuthException exception) {
        return ResponseEntity.status(exception.getStatus())
                .body(Map.of("error", exception.getMessage()));
    }
}
