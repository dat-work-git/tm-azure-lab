package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.api.DataResponseFactory;
import com.service.teammanagementv2.common.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionStoreFailureFilterTest {

    @Test
    void mapsRedisConnectionFailureToServiceUnavailableEnvelope() throws Exception {
        DataResponseFactory factory = mock(DataResponseFactory.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        when(factory.error(any(ErrorCode.class), any(), any())).thenReturn(null);
        SessionStoreFailureFilter filter = new SessionStoreFailureFilter(factory, objectMapper);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/service/auth/me");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
            throw new RedisConnectionFailureException("redis down");
        };

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        verify(factory).error(ErrorCode.SESSION_STORE_UNAVAILABLE, null, request);
        verify(objectMapper).writeValue(any(java.io.OutputStream.class), any());
    }
}
