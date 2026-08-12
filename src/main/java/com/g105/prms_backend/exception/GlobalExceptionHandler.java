package com.g105.prms_backend.exception;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import java.util.LinkedHashMap;
import java.util.Map;
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AppException.class)
    public ResponseEntity<Map<String,String>> handle(AppException ex) {
        return ResponseEntity.status(ex.getStatus()).body(Map.of("message", ex.getMessage()));
    }

    // BUG-013 / TDS Table 58: @Valid validation failures must return 400 with field-level
    // messages, not fall through to the generic 500 handler below.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String,Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String,String> fieldErrors = new LinkedHashMap<>();
        for (var err : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(err.getField(), err.getDefaultMessage());
        }
        Map<String,Object> body = new LinkedHashMap<>();
        body.put("message", "Dữ liệu không hợp lệ");
        body.put("errors", fieldErrors);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    // Request hỏng ở phía CLIENT (thiếu tham số bắt buộc, thiếu phần multipart, sai kiểu,
    // JSON không đọc được) là lỗi 4xx. Trước khi bắt riêng, chúng rơi vào handler
    // Exception.class bên dưới và trả 500 — vừa sai ngữ nghĩa, vừa làm hệ thống giám sát
    // báo động nhầm là lỗi máy chủ. Phát hiện qua integration test: 7 endpoint có
    // @RequestParam bắt buộc đều trả 500 khi thiếu tham số.
    @ExceptionHandler({
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class
    })
    public ResponseEntity<Map<String,String>> handleBadRequest(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", "Yêu cầu không hợp lệ: thiếu hoặc sai định dạng tham số."));
    }

    // @PreAuthorize từ chối -> Spring Security ném AccessDeniedException TRONG lúc gọi
    // controller, tức là bên trong DispatcherServlet. Nó đi thẳng vào @RestControllerAdvice
    // này chứ không tới được ExceptionTranslationFilter, nên nếu không bắt riêng thì handler
    // Exception.class bên dưới nuốt mất và trả 500.
    // Hậu quả trước khi sửa: MỌI endpoint gọi sai vai trò đều trả 500 thay vì 403, vi phạm
    // NFR-SEC02 và làm sai toàn bộ test case Security trong workbook L2.
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<Map<String,String>> handleAccessDenied(
            org.springframework.security.access.AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", "Bạn không có quyền thực hiện thao tác này."));
    }

    // BUG-012: never leak raw exception messages (stack traces, SQL/entity details) to the
    // client. Log the full detail server-side for diagnostics and return a generic message.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String,String>> handle(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("message", "Đã xảy ra lỗi hệ thống. Vui lòng thử lại sau."));
    }
}
