package com.example.library.exception;

/**
 * 表单或查询参数校验失败。Servlet 统一映射为 400，并把提示回填到页面。
 */
public class ValidationException extends BusinessException {
    private final String field;

    public ValidationException(String message, String field) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
