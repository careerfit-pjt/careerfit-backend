package com.careerfit.global.aiclient;

import com.careerfit.global.aiclient.dto.AiResponse;
import com.careerfit.global.aiclient.dto.FeedbackRequest;
import com.careerfit.global.aiclient.dto.FeedbackResult;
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
 * AI 서버의 자소서 첨삭 API 호출 (6-05).
 * AI 서버는 글만 만들고, 어느 부문으로 볼지 고르기와 저장은 백엔드(CoverLetterFeedbackService)가 한다.
 */
@Slf4j
@Component
public class AiFeedbackClient {

    private static final ParameterizedTypeReference<AiResponse<FeedbackResult>> FEEDBACK_RESPONSE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient aiRestClient;

    public AiFeedbackClient(@Qualifier("aiLlmRestClient") RestClient aiRestClient) {
        this.aiRestClient = aiRestClient;
    }

    /** 첨삭 글. AI 서버가 꺼져 있거나 4xx · 5xx 이거나, 글이 비어 있으면 AI_FAILED */
    public String feedback(FeedbackRequest request) {
        AiResponse<FeedbackResult> response;
        try {
            response = aiRestClient.post()
                    .uri("/cover-letters/feedback")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(FEEDBACK_RESPONSE);
        } catch (RestClientException e) {
            log.warn("AI 서버 자소서 첨삭 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        if (response == null || response.data() == null || response.data().feedback() == null
                || response.data().feedback().isBlank()) {
            log.warn("AI 서버 자소서 첨삭 응답이 비어 있음");
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        return response.data().feedback().strip();
    }
}
