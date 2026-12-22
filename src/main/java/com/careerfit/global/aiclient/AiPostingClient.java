package com.careerfit.global.aiclient;

import com.careerfit.global.aiclient.dto.AiResponse;
import com.careerfit.global.aiclient.dto.RequirementSplitRequest;
import com.careerfit.global.aiclient.dto.RequirementSplitResult;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * AI 서버의 공고 정리 API 호출 (3-03).
 * AI 서버는 계산만 하고, 결과 저장은 백엔드(PostingParseService)가 한다.
 */
@Slf4j
@Component
public class AiPostingClient {

    private static final ParameterizedTypeReference<AiResponse<RequirementSplitResult>> SPLIT_RESPONSE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient aiRestClient;

    public AiPostingClient(@Qualifier("aiRestClient") RestClient aiRestClient) {
        this.aiRestClient = aiRestClient;
    }

    /**
     * 공고 제목 · 본문 → 부문별 요건 (POST /postings/requirements).
     * AI 서버가 꺼져 있거나 4xx · 5xx · 빈 응답이면 AI_FAILED
     */
    public RequirementSplitResult splitRequirements(String title, String rawContent) {
        AiResponse<RequirementSplitResult> response;
        try {
            response = aiRestClient.post()
                    .uri("/postings/requirements")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new RequirementSplitRequest(title, rawContent))
                    .retrieve()
                    .body(SPLIT_RESPONSE);
        } catch (RestClientException e) {
            log.warn("AI 서버 요건 나누기 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        if (response == null || response.data() == null || response.data().positions() == null) {
            log.warn("AI 서버 요건 나누기 응답이 비어 있음");
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        return response.data();
    }
}
