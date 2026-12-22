package com.careerfit.posting.dto;

/**
 * 다시 정리할 공고 한 건 (3-03). AI 서버에 title · rawContent 를 보내고,
 * 부문 근무지가 본문에 없으면 region 을 쓴다.
 */
public record ParseTarget(
        Long id,
        String title,
        String rawContent,
        String region
) {
}
