package com.service.teammanagementv2.common.security;

import tools.jackson.databind.ObjectMapper;
import com.service.teammanagementv2.common.api.DataResponseFactory;
import com.service.teammanagementv2.common.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;
    private final DataResponseFactory responseFactory;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper, DataResponseFactory responseFactory) {
        this.objectMapper = objectMapper;
        this.responseFactory = responseFactory;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
                response.getOutputStream(),
                responseFactory.error(ErrorCode.AUTH_UNAUTHORIZED, null, request)
        );
    }
}
