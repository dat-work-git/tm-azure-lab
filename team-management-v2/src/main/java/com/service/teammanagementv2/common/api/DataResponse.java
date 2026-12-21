package com.service.teammanagementv2.common.api;

import lombok.Getter;

import java.time.Instant;

@Getter
public class DataResponse<T> {

    private final ResponseStatus status;
    private final String code;
    private final String message;
    private final String path;
    private final Instant timestamp;
    private final T data;

    public DataResponse(
            ResponseStatus status,
            String code,
            String message,
            String path,
            Instant timestamp,
            T data
    ) {
        this.status = status;
        this.code = code;
        this.message = message;
        this.path = path;
        this.timestamp = timestamp;
        this.data = data;
    }
}
