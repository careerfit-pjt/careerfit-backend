package com.careerfit.posting.dto;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;

/**
 * 공고 목록 조회 조건 (2-10). 컨트롤러가 받은 쿼리 값을 검사해서 만든다.
 * 잘못된 값이 하나라도 있으면 400 VALIDATION_ERROR, details 에 칸별 문구를 모두 담는다.
 *
 * @param q        검색어 (공고 제목 · 기업 이름 · 키워드). null 이면 검색 안 함
 * @param regions  지역 코드 → job_postings.location_codes 와 하나라도 겹치면 통과. 비면 거르지 않음
 * @param roles    직무 코드 → job_postings.job_codes 와 겹침
 * @param jobTypes 고용 형태 → job_postings.job_type_codes 와 겹침
 */
public record JobPostingSearchCondition(
        String q,
        List<String> regions,
        List<String> roles,
        Career career,
        List<String> jobTypes,
        StatusFilter status,
        Sort sort,
        int page,
        int size
) {

    public static final int MAX_SIZE = 50;
    public static final int MAX_Q_LENGTH = 100;

    /** career: new = 신입 지원 가능, exp = 경력자 지원 가능(신입만 뽑는 공고 제외), any = 거르지 않음(기본) */
    public enum Career {
        NEW, EXP, ANY
    }

    /** status: 기본 open (마감 공고는 따로 골라야 보임) */
    public enum StatusFilter {
        OPEN, CLOSED, ALL
    }

    /** sort: latest = 최신 게시순(기본), deadline = 마감 임박순 */
    public enum Sort {
        LATEST, DEADLINE
    }

    public static JobPostingSearchCondition of(String q, List<String> regions, List<String> roles, String career,
                                               List<String> jobTypes, String status, String sort, int page, int size) {
        Map<String, Object> errors = new LinkedHashMap<>();

        String keyword = (q == null || q.isBlank()) ? null : q.trim();
        if (keyword != null && keyword.length() > MAX_Q_LENGTH) {
            errors.put("q", "검색어는 " + MAX_Q_LENGTH + "자까지 넣을 수 있어요.");
        }
        Career careerFilter = parse(Career.class, career, Career.ANY);
        if (careerFilter == null) {
            errors.put("career", "career는 new, exp, any 중 하나로 보내 주세요.");
        }
        StatusFilter statusFilter = parse(StatusFilter.class, status, StatusFilter.OPEN);
        if (statusFilter == null) {
            errors.put("status", "status는 open, closed, all 중 하나로 보내 주세요.");
        }
        Sort sortOrder = parse(Sort.class, sort, Sort.LATEST);
        if (sortOrder == null) {
            errors.put("sort", "sort는 latest, deadline 중 하나로 보내 주세요.");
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
        return new JobPostingSearchCondition(keyword, clean(regions), clean(roles), careerFilter, clean(jobTypes),
                statusFilter, sortOrder, page, size);
    }

    /** 필터 없이 상태 · 정렬 · 페이지만 정하는 경우 */
    public static JobPostingSearchCondition of(String status, String sort, int page, int size) {
        return of(null, null, null, null, null, status, sort, page, size);
    }

    /** LIMIT 다음에 건너뛸 줄 수. page 는 1부터 센다 */
    public int offset() {
        return (page - 1) * size;
    }

    /** 앞뒤 공백 · 빈 값 · 중복을 뺀다. "regions=101000," 같은 값도 안전하게 */
    private static List<String> clean(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
    }

    /** 비었으면 기본값, 소문자 이름이 맞으면 그 값, 틀리면 null */
    private static <E extends Enum<E>> E parse(Class<E> type, String value, E defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        for (E constant : type.getEnumConstants()) {
            if (constant.name().toLowerCase().equals(value.trim())) {
                return constant;
            }
        }
        return null;
    }
}
