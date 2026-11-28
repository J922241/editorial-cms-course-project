package edu.course.cms.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class Errors {
    private static final Logger LOG = LoggerFactory.getLogger(Errors.class);

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiResponse<Void>> business(ResponseStatusException e) {
        return error(e.getStatusCode(), e.getReason());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> integrity() {
        return error(HttpStatus.CONFLICT, "名称已存在或记录仍被其他业务引用");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> other(Exception e) {
        if (e instanceof ErrorResponse invalid) {
            String message = invalid.getStatusCode().value() == 400 ? "请求参数或 JSON 格式有误" : "接口不可用";
            return error(invalid.getStatusCode(), message);
        }
        LOG.error("处理请求失败", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "服务暂时无法处理请求");
    }

    private ResponseEntity<ApiResponse<Void>> error(HttpStatusCode status, String message) {
        return ResponseEntity.status(status).body(new ApiResponse<>(status.value(), message, null));
    }
}
