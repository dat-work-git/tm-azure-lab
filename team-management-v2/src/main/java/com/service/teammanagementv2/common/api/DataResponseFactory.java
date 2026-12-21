package com.service.teammanagementv2.common.api;

import com.service.teammanagementv2.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

@Component
public class DataResponseFactory {

    private final Clock clock;

    public DataResponseFactory() {
        this(Clock.systemUTC());
    }

    public DataResponseFactory(Clock clock) {
        this.clock = clock;
    }

    public <T> DataResponse<T> success(T data, HttpServletRequest request) {
        return new DataResponse<>(
                ResponseStatus.SUCCESS,
                "SUCCESS",
                "Success",
                request.getRequestURI(),
                Instant.now(clock),
                data
        );
    }

    public <T> DataResponse<T> error(ErrorCode errorCode, T data, HttpServletRequest request) {
        return new DataResponse<>(
                ResponseStatus.ERROR,
                errorCode.getCode(),
                errorCode.getDefaultMessage(),
                request.getRequestURI(),
                Instant.now(clock),
                data
        );
    }
}
