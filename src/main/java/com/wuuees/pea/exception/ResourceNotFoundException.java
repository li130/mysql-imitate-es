package com.wuuees.pea.exception;

/**
 * 资源不存在异常，统一映射为 HTTP 404。
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
