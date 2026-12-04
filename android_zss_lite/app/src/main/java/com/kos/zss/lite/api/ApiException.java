package com.kos.zss.lite.api;

public class ApiException extends Exception {
    public final String code;
    public ApiException(String code, String message) {
        super(message);
        this.code = code;
    }
}
