package com.truthgarnet.shopping.common;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import lombok.extern.slf4j.Slf4j;

@Slf4j 
@RestControllerAdvice
public class GlobalExceptionalHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handlerServerException(Exception e) {
        List<FieldErrorResponse> error = List.of();

        ErrorCode errorCode = ErrorCode.INTERNAL_SERVER_ERROR;
        ErrorResponse fieldErrorResponses = new ErrorResponse(error, errorCode.getCode(), errorCode.getMessage());

        log.error("서버 에러: ", e);

        return new ResponseEntity<>(fieldErrorResponses, errorCode.getHttpStatus());
    }

    @ExceptionHandler(CustomException.class)
    public ResponseEntity<ErrorResponse> handlerCustomException(CustomException e) {
        ErrorResponse fieldErrorResponses = new ErrorResponse(e.getErrors(), e.getCode(), e.getMessage());

        return new ResponseEntity<>(fieldErrorResponses, e.getHttpStatus());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldErrorResponse> errors = ex.getFieldErrors().stream().map(
            fieldError -> new FieldErrorResponse(fieldError.getField(), fieldError.getDefaultMessage())).toList();
        ErrorCode errorCode = ErrorCode.INVALID_INPUT;

        ErrorResponse fieldErrorResponse = new ErrorResponse(errors, errorCode.getCode(), errorCode.getMessage());

        return new ResponseEntity<>(fieldErrorResponse, errorCode.getHttpStatus());
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        List<FieldErrorResponse> errors = List.of();
        
        ErrorCode errorCode = getErrorCode(statusCode);

        ErrorResponse errorResponse = new ErrorResponse(errors, errorCode.getCode(), errorCode.getMessage());

        String path = request.getDescription(false);
        if (statusCode.is4xxClientError()) {
            if (statusCode == HttpStatusCode.valueOf(404)) {
                log.warn("존재하지 않는 경로: {}", path);
            } else {
                log.warn("에러 발생 경로: {}, 메세지: {}", path, ex.getMessage());
            }
        } else {
            log.error("서버 에러 발생: {}", path, ex);
        }

        return new ResponseEntity<>(errorResponse, statusCode);
    }

    private ErrorCode getErrorCode(HttpStatusCode statusCode) {
        if (statusCode == HttpStatusCode.valueOf(404)) return ErrorCode.NOT_FOUND;
        return statusCode.is4xxClientError() ?  ErrorCode.INVALID_INPUT : ErrorCode.INTERNAL_SERVER_ERROR;
    }

}
