package com.careerfit.global.error;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * 모든 예외를 {"error": {...}} 모양으로 바꿔 준다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
        ErrorCode code = e.getErrorCode();
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, e.getDetails()));
    }

    /** @Valid 검사 실패 → 400, details에 칸별 메시지 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
        Map<String, Object> details = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(f -> details.putIfAbsent(toSnakeCase(f.getField()), f.getDefaultMessage()));
        ErrorCode code = ErrorCode.VALIDATION_ERROR;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, details));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException e) {
        Map<String, Object> details = Map.of("body", "JSON 요청 본문을 확인해 주세요.");
        if (e.getCause() instanceof MismatchedInputException mismatch && !mismatch.getPath().isEmpty()) {
            String field = mismatch.getPath().getFirst().getPropertyName();
            if (field != null) {
                details = Map.of(field, "입력값의 형식을 확인해 주세요.");
            }
        }
        ErrorCode code = ErrorCode.VALIDATION_ERROR;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, details));
    }

    /** ?page=abc 처럼 쿼리 값의 형식이 틀림 → 400, details에 그 칸 이름 (2-10) */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        Map<String, Object> details = Map.of(e.getName(), "입력값의 형식을 확인해 주세요.");
        ErrorCode code = ErrorCode.VALIDATION_ERROR;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, details));
    }

    /**
     * /job-postings/%20 처럼 번호 자리가 공백이라 값이 비어 버림 → 400, details에 그 칸 이름.
     * 주소 설정이 틀려서 나는 경우(값을 바꾸기 전부터 없음)는 서버 잘못이라 그대로 500 으로 둔다.
     */
    @ExceptionHandler(MissingPathVariableException.class)
    public ResponseEntity<ErrorResponse> handleBlankPath(MissingPathVariableException e) {
        if (!e.isMissingAfterConversion()) {
            return handleUnexpected(e);
        }
        Map<String, Object> details = Map.of(e.getVariableName(), "입력값의 형식을 확인해 주세요.");
        ErrorCode code = ErrorCode.VALIDATION_ERROR;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, details));
    }

    /** 업로드 파일이 서버 한도(spring.servlet.multipart)를 넘음 → 413 (2-08) */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleTooLarge(MaxUploadSizeExceededException e) {
        ErrorCode code = ErrorCode.FILE_TOO_LARGE;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, null));
    }

    /** multipart 본문이 깨짐 → 400 (2-08) */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipart(MultipartException e) {
        Map<String, Object> details = Map.of("file", "파일 업로드 요청을 확인해 주세요.");
        ErrorCode code = ErrorCode.VALIDATION_ERROR;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, details));
    }

    /**
     * 수정하던 줄이 그사이 다른 요청에서 지워짐 → 404 (예: 지원 기록을 지우는 중에 단계 변경이 옴).
     * @Version 을 쓰는 엔티티가 없어서 이 예외는 "UPDATE 할 줄이 없어졌다"는 뜻뿐이다.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleRowGone(ObjectOptimisticLockingFailureException e) {
        ErrorCode code = ErrorCode.NOT_FOUND;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, null));
    }

    /** 없는 주소 → 404 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NoResourceFoundException e) {
        ErrorCode code = ErrorCode.NOT_FOUND;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, null));
    }

    /** GET /auth/signup처럼 주소는 맞는데 방식이 틀림 → 405 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        ErrorCode code = ErrorCode.METHOD_NOT_ALLOWED;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, null));
    }

    /** Content-Type이 application/json이 아님 → 415 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        ErrorCode code = ErrorCode.UNSUPPORTED_MEDIA_TYPE;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, null));
    }

    /** 예상 못 한 에러 → 500 (내용은 로그에만, 응답에는 안 보여 줌) */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        log.error("처리하지 못한 예외", e);
        ErrorCode code = ErrorCode.INTERNAL_ERROR;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, null));
    }

    /** 자바 필드 이름(newPassword) → JSON 칸 이름(new_password). 응답 칸 이름 규칙과 맞춰야 됨 */
    private static String toSnakeCase(String field) {
        return field.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
    }
}
