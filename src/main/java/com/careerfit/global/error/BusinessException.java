package com.careerfit.global.error;

import java.util.Map;

/**
 * 서비스에서 규칙 위반을 알릴 때 던진다.
 * 예: throw new BusinessException(ErrorCode.NOT_FOUND);
 *     throw new BusinessException(ErrorCode.COVER_LETTER_EXISTS, Map.of("existing_id", 7));
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> details;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, null);
    }

    public BusinessException(ErrorCode errorCode, Map<String, Object> details) {
        super(errorCode.message());
        this.errorCode = errorCode;
        this.details = details;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Map<String, Object> getDetails() {
        return details;
    }
}
