package com.careerfit.recommend.dto;

import java.util.List;

/**
 * 점수를 계산할 회원 (4-03).
 *
 * @param resumeId      대표 이력서. 대표가 없거나 대표에 정리된 줄이 없으면 null = 가입 폼으로 계산
 * @param embedding     이력서 좌표, 폼으로 계산하면 폼 좌표 (pgvector 글자 표기). 이력서 줄 좌표까지 다 채워져야 값이 있고,
 *                      아직이면 null (4-02 가 저장 뒤에 채운다)
 * @param tags          보유 기술 + 자격증. 폼으로 계산할 때 이력서 줄 대신 요건과 비교한다
 */
public record ScoringTarget(
        Long resumeId,
        String embedding,
        List<String> desiredRoles,
        List<String> desiredRegions,
        List<String> employmentTypes,
        int careerYears,
        String educationLevel,
        List<String> tags
) {
}
