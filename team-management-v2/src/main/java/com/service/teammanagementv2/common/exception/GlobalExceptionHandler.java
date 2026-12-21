package com.service.teammanagementv2.common.exception;

import com.service.teammanagementv2.common.api.DataResponse;
import com.service.teammanagementv2.common.api.DataResponseFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.persistence.OptimisticLockException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import jakarta.validation.ConstraintViolationException;
import java.util.List;

@Slf4j
@RestControllerAdvice(basePackages = "com.service.teammanagementv2")
public class GlobalExceptionHandler {

    private final DataResponseFactory responseFactory;

    public GlobalExceptionHandler(DataResponseFactory responseFactory) {
        this.responseFactory = responseFactory;
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<DataResponse<Void>> handleBusiness(
            BusinessException exception,
            HttpServletRequest request
    ) {
        ErrorCode errorCode = exception.getErrorCode();
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(responseFactory.error(errorCode, null, request));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<DataResponse<List<FieldViolationResponse>>> handleBodyValidation(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        List<FieldViolationResponse> violations = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error -> new FieldViolationResponse(error.getField(), error.getDefaultMessage()))
                .toList();
        return validationResponse(violations, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<DataResponse<List<FieldViolationResponse>>> handleConstraintValidation(
            ConstraintViolationException exception,
            HttpServletRequest request
    ) {
        List<FieldViolationResponse> violations = exception.getConstraintViolations()
                .stream()
                .map(error -> new FieldViolationResponse(error.getPropertyPath().toString(), error.getMessage()))
                .toList();
        return validationResponse(violations, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<DataResponse<List<FieldViolationResponse>>> handleMethodValidation(
            HandlerMethodValidationException exception,
            HttpServletRequest request
    ) {
        List<FieldViolationResponse> violations = exception.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldViolationResponse(
                                result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .toList();
        return validationResponse(violations, request);
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<DataResponse<List<FieldViolationResponse>>> handleBind(
            BindException exception,
            HttpServletRequest request
    ) {
        List<FieldViolationResponse> violations = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error -> new FieldViolationResponse(error.getField(), error.getDefaultMessage()))
                .toList();
        return validationResponse(violations, request);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<DataResponse<Void>> handleBadRequest(
            Exception exception,
            HttpServletRequest request
    ) {
        return ResponseEntity.badRequest()
                .body(responseFactory.error(ErrorCode.REQUEST_BAD_FORMAT, null, request));
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<DataResponse<Void>> handleOptimisticConflict(
            Exception exception,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(ErrorCode.DATA_STALE_VERSION.getHttpStatus())
                .body(responseFactory.error(ErrorCode.DATA_STALE_VERSION, null, request));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<DataResponse<Void>> handleDataConflict(
            DataIntegrityViolationException exception,
            HttpServletRequest request
    ) {
        log.warn("Data conflict on {} {}", request.getMethod(), request.getRequestURI());
        return ResponseEntity.status(ErrorCode.DATA_CONFLICT.getHttpStatus())
                .body(responseFactory.error(ErrorCode.DATA_CONFLICT, null, request));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<DataResponse<Void>> handleUploadTooLarge(
            MaxUploadSizeExceededException exception,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(ErrorCode.USER_AVATAR_TOO_LARGE.getHttpStatus())
                .body(responseFactory.error(ErrorCode.USER_AVATAR_TOO_LARGE, null, request));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<DataResponse<Void>> handleUnknown(
            Exception exception,
            HttpServletRequest request
    ) {
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), exception);
        return ResponseEntity.internalServerError()
                .body(responseFactory.error(ErrorCode.SYSTEM_INTERNAL, null, request));
    }

    private ResponseEntity<DataResponse<List<FieldViolationResponse>>> validationResponse(
            List<FieldViolationResponse> violations,
            HttpServletRequest request
    ) {
        return ResponseEntity.badRequest()
                .body(responseFactory.error(ErrorCode.VALIDATION, violations, request));
    }
}
