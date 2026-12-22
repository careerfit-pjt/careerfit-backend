package com.careerfit.recommend.dto;

/** "빈 좌표를 끝까지 채웠다"는 알림 (4-02). 채울 줄이 없었어도 보내고, AI 서버가 꺼져서 멈췄으면 안 보낸다 */
public record EmbeddingFilledEvent(
        EmbeddingScope scope
) {
}
