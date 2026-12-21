package com.service.teammanagementv2.common.api;

import com.service.teammanagementv2.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class DataResponseFactoryTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final DataResponseFactory factory = new DataResponseFactory(clock);

    @Test
    void createsSuccessResponseWithRequestPathAndTimestamp() {
        HttpServletRequest request = request("/service/auth/me");

        DataResponse<String> response = factory.success("ok", request);

        assertThat(response.getStatus()).isEqualTo(ResponseStatus.SUCCESS);
        assertThat(response.getPath()).isEqualTo("/service/auth/me");
        assertThat(response.getTimestamp()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(response.getData()).isEqualTo("ok");
    }

    @Test
    void createsErrorResponseFromErrorCode() {
        DataResponse<Void> response = factory.error(ErrorCode.AUTH_UNAUTHORIZED, null, request("/service/users"));

        assertThat(response.getStatus()).isEqualTo(ResponseStatus.ERROR);
        assertThat(response.getCode()).isEqualTo(ErrorCode.AUTH_UNAUTHORIZED.getCode());
        assertThat(response.getMessage()).isEqualTo(ErrorCode.AUTH_UNAUTHORIZED.getDefaultMessage());
    }

    private MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(path);
        return request;
    }
}
