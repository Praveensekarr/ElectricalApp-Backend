package com.balajielectricals.store.exception;

/** A well-formed request that violates a business rule (invalid coupon, bad GSTIN, ...). HTTP 422. */
public class BusinessRuleException extends ApiException {
    public BusinessRuleException(String code, String message) {
        super(422, code, message);
    }
}
