package com.icppfit.backend.common;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static ResponseEntity<Map<String, String>> body(int status, String code, String message) {
        return ResponseEntity.status(status).body(Map.of("code", code, "message", message));
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> api(ApiException e) {
        return body(e.getStatus(), e.getCode(), e.getMessage());
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getAllErrors().stream().findFirst()
                .map(x -> x.getDefaultMessage()).orElse("입력값을 확인해 주세요.");
        return body(400, "BAD_INPUT", message);
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> unreadable(HttpMessageNotReadableException e) {
        return body(400, "BAD_FORMAT", "요청 형식이 올바르지 않아요.");
    }

    /** 동시에 들어온 중복 요청은 DB의 unique 제약에서 걸린다. */
    @ExceptionHandler
    public ResponseEntity<Map<String, String>> conflict(DataIntegrityViolationException e) {
        return body(409, "DUPLICATE", "이미 등록되어 있어요.");
    }
}
