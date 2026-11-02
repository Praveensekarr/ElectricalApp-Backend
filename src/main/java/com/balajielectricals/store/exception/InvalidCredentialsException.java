package com.balajielectricals.store.exception;

public class InvalidCredentialsException extends ApiException {
    public InvalidCredentialsException() {
        super(401, "INVALID_CREDENTIALS", "Invalid username or password");
    }
}
