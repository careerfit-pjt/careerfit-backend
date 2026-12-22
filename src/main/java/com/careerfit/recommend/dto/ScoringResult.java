package com.careerfit.recommend.dto;

import java.util.List;

/**
 * 회원 한 명의 채점 결과 (4-03).
 * status 가 SCORED 가 아니면 scores 가 비어 있어도 "맞는 공고가 없다"는 뜻이 아니다. 저장해 둔 추천을 지우면 안 된다.
 *
 * @param resumeId           계산에 쓴 이력서 (recommendations.resume_id). null 이면 가입 폼으로 계산
 * @param scores             조건에 맞는 부문의 점수, 높은 순. 추천 최저 점수보다 낮은 부문도 들어 있다
 * @param pendingPositionIds 조건에는 맞지만 부문이나 요건의 좌표가 덜 채워져 이번에 채점하지 못한 부문. 채워진 뒤 다시 부른다
 */
public record ScoringResult(
        Status status,
        Long resumeId,
        List<PositionScore> scores,
        List<Long> pendingPositionIds
) {

    public enum Status {

        SCORED,

        /** 가입 폼을 끝내지 않은 회원이라 비교할 조건이 없음 */
        NO_PROFILE,

        /** 회원 쪽 좌표가 아직 안 채워짐. 채워진 뒤 다시 부른다 */
        EMBEDDING_PENDING
    }

    public static ScoringResult notScored(Status status) {
        return new ScoringResult(status, null, List.of(), List.of());
    }
}
