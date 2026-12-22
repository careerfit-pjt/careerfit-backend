package com.careerfit.global.aiclient.dto;

import java.util.List;

/**
 * AI 서버 POST /embed 응답의 data (4-01).
 *
 * @param model      좌표를 만든 모델. 모델이 다른 좌표끼리는 비교하면 안 된다
 * @param dimension  좌표 1개의 숫자 개수 (DB vector(1024) 와 같음)
 * @param embeddings 보낸 글자와 같은 순서 · 같은 개수
 */
public record EmbedResult(
        String model,
        int dimension,
        List<float[]> embeddings
) {
}
