package com.newgen.ai.llm;

public class LlmProviderException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int statusCode;
    private final boolean missingConfiguration;

    public LlmProviderException(String message, int statusCode, boolean missingConfiguration) {
        super(message);
        this.statusCode = statusCode;
        this.missingConfiguration = missingConfiguration;
    }

    public LlmProviderException(String message, int statusCode, boolean missingConfiguration, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.missingConfiguration = missingConfiguration;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public boolean isMissingConfiguration() {
        return missingConfiguration;
    }
}
