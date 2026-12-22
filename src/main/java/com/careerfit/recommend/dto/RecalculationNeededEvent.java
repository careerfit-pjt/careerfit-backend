package com.careerfit.recommend.dto;

/**
 * "이 회원의 추천을 다시 계산해야 한다"는 알림 (5-01). 가입 폼 · 대표 이력서가 바뀌는 곳이 보낸다.
 * 저장이 커밋된 뒤에 뒤에서 계산하므로, 보내는 쪽은 계산을 기다리지 않는다
 */
public record RecalculationNeededEvent(
        long userId
) {
}
