package com.service.teammanagementv2.common.exception;

import lombok.Getter;

@Getter
public class FieldViolationResponse {

    private final String field;
    private final String message;

    public FieldViolationResponse(String field, String message) {
        this.field = field;
        this.message = message;
    }
}
