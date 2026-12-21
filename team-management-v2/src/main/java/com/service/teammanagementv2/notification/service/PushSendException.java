package com.service.teammanagementv2.notification.service;

public class PushSendException extends RuntimeException {
    private final String code;
    private final boolean retryable;
    private final boolean invalidToken;

    public PushSendException(String code, boolean retryable, boolean invalidToken, Throwable cause) {
        super("Push delivery failed: " + code, cause);
        this.code = code;
        this.retryable = retryable;
        this.invalidToken = invalidToken;
    }

    public String getCode() { return code; }
    public boolean isRetryable() { return retryable; }
    public boolean isInvalidToken() { return invalidToken; }
}
