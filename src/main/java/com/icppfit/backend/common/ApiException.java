package com.icppfit.backend.common;

/** {"code", "message"} 형식으로 응답할 오류. */
public class ApiException extends RuntimeException {
    private final int status;
    private final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int getStatus() { return status; }
    public String getCode() { return code; }

    public static ApiException unauthorized() {
        return new ApiException(401, "UNAUTHORIZED", "로그인이 필요해요.");
    }

    public static ApiException forbidden() {
        return new ApiException(403, "FORBIDDEN", "권한이 없어요.");
    }

    public static ApiException notFound(String message) {
        return new ApiException(404, "NOT_FOUND", message);
    }
}
