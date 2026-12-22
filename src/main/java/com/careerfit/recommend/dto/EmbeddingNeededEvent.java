package com.careerfit.recommend.dto;

/**
 * "좌표를 채울 줄이 생겼다"는 알림 (4-02). 줄을 저장하는 쪽이 ApplicationEventPublisher 로 보낸다.
 * 저장이 커밋된 뒤에 뒤에서 채우므로, 보내는 쪽은 AI 서버를 기다리지 않고 AI 서버가 꺼져 있어도 저장은 된다.
 */
public record EmbeddingNeededEvent(
        EmbeddingScope scope
) {
}
