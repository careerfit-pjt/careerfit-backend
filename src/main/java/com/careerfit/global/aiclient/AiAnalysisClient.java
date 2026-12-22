package com.careerfit.global.aiclient;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.careerfit.global.aiclient.dto.AiResponse;
import com.careerfit.global.aiclient.dto.VerdictRequest;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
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
 * AI 서버의 자세히 분석 API 호출 (6-02).
 * AI 서버는 계산만 하고, 결과 저장은 백엔드(AnalysisService)가 한다.
 */
@Slf4j
@Component
public class AiAnalysisClient {

    private static final Set<String> VERDICTS = Set.of("met", "partial", "unmet");

    private static final ParameterizedTypeReference<AiResponse<VerdictResult>> VERDICT_RESPONSE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient aiRestClient;

    public AiAnalysisClient(@Qualifier("aiLlmRestClient") RestClient aiRestClient) {
        this.aiRestClient = aiRestClient;
    }

    /**
     * 부문 요건 + 이력서 줄 → 요건마다 판정 1개 (POST /analyses/verdicts).
     * AI 서버가 꺼져 있거나 4xx · 5xx 이거나, 요건당 1개가 아닌 답이 오면 AI_FAILED
     */
    public List<Verdict> judge(VerdictRequest request) {
        AiResponse<VerdictResult> response;
        try {
            response = aiRestClient.post()
                    .uri("/analyses/verdicts")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(VERDICT_RESPONSE);
        } catch (RestClientException e) {
            log.warn("AI 서버 요건별 판정 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        if (response == null || response.data() == null || response.data().items() == null
                || !matches(request, response.data().items())) {
            log.warn("AI 서버 요건별 판정 응답이 보낸 요건 · 이력서 줄과 맞지 않음");
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        return response.data().items();
    }

    /** 보낸 요건마다 정확히 1개이고, 근거 줄은 보낸 이력서 줄 중 하나인지 */
    private static boolean matches(VerdictRequest request, List<Verdict> verdicts) {
        Set<Long> requirementIds = ids(request.requirements());
        Set<Long> resumeItemIds = ids(request.resumeItems());
        Set<Long> judged = new HashSet<>();
        for (Verdict v : verdicts) {
            boolean valid = judged.add(v.requirementId())
                    && v.verdict() != null && VERDICTS.contains(v.verdict())
                    && v.reason() != null
                    && (v.resumeItemId() == null || resumeItemIds.contains(v.resumeItemId()));
            if (!valid) {
                return false;
            }
        }
        return judged.equals(requirementIds);
    }

    private static Set<Long> ids(List<Line> lines) {
        return lines.stream().map(Line::id).collect(Collectors.toSet());
    }
}
