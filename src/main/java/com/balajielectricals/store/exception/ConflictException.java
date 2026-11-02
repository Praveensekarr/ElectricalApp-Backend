package com.balajielectricals.store.exception;

/** The request conflicts with current state (insufficient stock, illegal status change, ...). HTTP 409. */
public class ConflictException extends ApiException {
    public ConflictException(String code, String message) {
        super(409, code, message);
    }
}
