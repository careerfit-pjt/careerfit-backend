package com.careerfit.global.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * 에러 코드 모음. 새 코드는 API 명세(openapi.yaml)와 같은 이름으로 여기에 추가한다.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 공통
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "입력값을 확인해 주세요."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요해요."),
    /** 서명은 맞는데 유효 시간(careerfit.jwt.expires-in)이 지난 토큰. 화면은 로그인 화면으로 보낸다 */
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "로그인이 만료됐어요. 다시 로그인해 주세요."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없어요."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "찾을 수 없어요."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식이에요."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "JSON 형식으로 보내 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "잠시 후 다시 시도해 주세요."),

    // 회원 (1-01 · 1-02)
    EMAIL_TAKEN(HttpStatus.CONFLICT, "이미 가입한 이메일이에요."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 틀렸어요."),

    // 가입 폼 (2-07)
    PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "가입 폼을 먼저 작성해 주세요."),

    // 회원정보 (2-04)
    WRONG_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "현재 비밀번호가 틀렸습니다."),
    PROFILE_REQUIRED(HttpStatus.CONFLICT, "가입 폼을 먼저 작성해 주세요."),

    // 자소서 (2-05)
    JOB_POSTING_NOT_FOUND(HttpStatus.NOT_FOUND, "공고를 찾을 수 없어요."),
    COVER_LETTER_EXISTS(HttpStatus.CONFLICT, "이 공고에 쓴 자소서가 이미 있어요."),

    // 지원 현황 (5-03)
    APPLICATION_EXISTS(HttpStatus.CONFLICT, "이미 지원 현황에 있는 공고예요."),

    // 이력서 (2-08)
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "PDF는 10MB까지 올릴 수 있어요."),
    NOT_PDF(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "PDF 파일만 올릴 수 있어요."),

    // 대표 이력서 (2-09)
    NOT_YOUR_RESUME(HttpStatus.FORBIDDEN, "본인 이력서만 대표로 정할 수 있어요."),

    // AI 서버 호출 (3-03)
    AI_FAILED(HttpStatus.BAD_GATEWAY, "잠시 후 다시 시도해 주세요."),

    // 자세히 분석 (6-02)
    POSITION_NOT_FOUND(HttpStatus.NOT_FOUND, "모집 부문을 찾을 수 없어요."),
    NO_REQUIREMENTS(HttpStatus.UNPROCESSABLE_CONTENT, "요건이 정리되지 않은 공고라 분석할 수 없어요."),
    NO_PRIMARY_RESUME(HttpStatus.UNPROCESSABLE_CONTENT, "대표 이력서를 먼저 정해 주세요."),
    NO_RESUME_ITEMS(HttpStatus.UNPROCESSABLE_CONTENT, "대표 이력서에 정리된 내용이 없어요. 이력서 내용을 먼저 채워 주세요."),

    // 자소서 첨삭 (6-05)
    NOT_LINKED_TO_POSTING(HttpStatus.UNPROCESSABLE_CONTENT, "공고에 연결된 자소서만 첨삭할 수 있어요."),
    NO_POSITIONS(HttpStatus.UNPROCESSABLE_CONTENT, "모집 부문이 정리되지 않은 공고라 첨삭할 수 없어요."),
    COVER_LETTER_CHANGED(HttpStatus.CONFLICT, "첨삭하는 동안 자소서가 바뀌었어요. 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;
}
