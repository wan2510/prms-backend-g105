package com.g105.prms_backend.exception;
import org.springframework.http.HttpStatus;
import lombok.Getter;
@Getter
public class AppException extends RuntimeException {
    private final HttpStatus status;
    public AppException(String msg, HttpStatus status) { super(msg); this.status = status; }
}
