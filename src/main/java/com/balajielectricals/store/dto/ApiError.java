package com.balajielectricals.store.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/** The one error shape returned by every endpoint. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(Instant timestamp, int status, String error, String code, String message,
                       String path, List<FieldViolation> violations) {

    public record FieldViolation(String field, String message) {
    }
}
