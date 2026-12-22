package com.careerfit.posting.dto;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 기업 목록 · 검색 조건 (3-06 기업 탐색). 잘못된 값이 하나라도 있으면 400 VALIDATION_ERROR, details 에 칸별 문구를 모두 담는다.
 *
 * @param q             기업 이름 일부 (대소문자 무시). null 이면 검색 안 함
 * @param includeClosed false(기본)면 채용 중인 공고가 있는 기업만
 */
public record CompanySearchCondition(String q, boolean includeClosed, int page, int size) {

    public static final int MAX_SIZE = 50;
    public static final int MAX_Q_LENGTH = 100;

    public static CompanySearchCondition of(String q, String includeClosed, int page, int size) {
        Map<String, Object> errors = new LinkedHashMap<>();
        String keyword = (q == null || q.isBlank()) ? null : q.trim();
        if (keyword != null && keyword.codePointCount(0, keyword.length()) > MAX_Q_LENGTH) {   // 이모지도 1자
            errors.put("q", "검색어는 " + MAX_Q_LENGTH + "자까지 넣을 수 있어요.");
        }
        Boolean closed = parseBoolean(includeClosed);
        if (closed == null) {
            errors.put("include_closed", "include_closed는 true, false 중 하나로 보내 주세요.");
        }
        if (page < 1) {
            errors.put("page", "page는 1 이상이어야 해요.");
        }
        if (size < 1 || size > MAX_SIZE) {
            errors.put("size", "size는 1~" + MAX_SIZE + " 사이여야 해요.");
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, errors);
        }
        return new CompanySearchCondition(keyword, closed, page, size);
    }

    /** LIMIT 다음에 건너뛸 줄 수. page 는 1부터 센다 */
    public long offset() {
        return (long) (page - 1) * size;
    }

    /** 비었으면 false, "true"/"false" 만 받는다. 틀리면 null */
    private static Boolean parseBoolean(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        return switch (value.trim()) {
            case "true" -> true;
            case "false" -> false;
            default -> null;
        };
    }
}
