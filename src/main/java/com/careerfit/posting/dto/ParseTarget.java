package com.careerfit.posting.dto;

/**
 * 다시 정리할 공고 한 건 (3-03). AI 서버에 title · rawContent 를 보내고,
 * 부문 근무지가 본문에 없으면 region 을 쓴다.
 *
 * @param pending 새 공고이거나 본문이 바뀐 공고. false 면 정리 규칙만 바꿔서 다시 돌리는 공고
 */
public record ParseTarget(
        Long id,
        String title,
        String rawContent,
        String region,
        boolean pending
) {
}
