package com.careerfit.global.response;

import java.util.List;

/**
 * 목록 응답 모양: {"data": [...], "page": {"page", "size", "total"}} (API 명세 공통 규칙)
 * page 는 1부터 센다. total 은 조건에 맞는 전체 개수 (이번 페이지 개수가 아님).
 */
public record PageResponse<T>(List<T> data, PageInfo page) {

    public static <T> PageResponse<T> of(List<T> data, int page, int size, long total) {
        return new PageResponse<>(data, new PageInfo(page, size, total));
    }

    public record PageInfo(int page, int size, long total) {
    }
}
