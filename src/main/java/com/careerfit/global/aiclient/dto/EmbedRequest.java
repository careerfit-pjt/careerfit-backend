package com.careerfit.global.aiclient.dto;

import java.util.List;

/** AI 서버 POST /embed 요청 (4-01). 한 번에 256개, 하나에 8,000자까지. 빈 글자가 있으면 400 */
public record EmbedRequest(
        List<String> texts
) {
}
