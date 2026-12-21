package com.service.teammanagementv2.common.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.Collection;

@RestControllerAdvice(basePackages = "com.service.teammanagementv2")
public class DataResponseAdvice implements ResponseBodyAdvice<Object> {

    private final DataResponseFactory responseFactory;
    private final HttpServletRequest request;

    public DataResponseAdvice(DataResponseFactory responseFactory, HttpServletRequest request) {
        this.responseFactory = responseFactory;
        this.request = request;
    }

    @Override
    public boolean supports(
            MethodParameter returnType,
            Class<? extends HttpMessageConverter<?>> converterType
    ) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest serverRequest,
            ServerHttpResponse serverResponse
    ) {
        if (body == null
                || body instanceof DataResponse<?>
                || body instanceof Resource
                || body instanceof byte[]
                || body instanceof Collection<?> && selectedContentType != null
                && !MediaType.APPLICATION_JSON.isCompatibleWith(selectedContentType)
                || selectedContentType != null
                && !MediaType.APPLICATION_JSON.isCompatibleWith(selectedContentType)
        ) {
            return body;
        }

        return responseFactory.success(body, request);
    }
}
