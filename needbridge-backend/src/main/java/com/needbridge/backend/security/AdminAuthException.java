package com.needbridge.backend.security;

import lombok.Getter;

/**
 * Signals an administrator authentication or registration failure
 * that must be reported with a specific HTTP status.
 */
@Getter
public class AdminAuthException extends RuntimeException {

    private final int status;

    public AdminAuthException(int status, String message) {
        super(message);
        this.status = status;
    }
}
