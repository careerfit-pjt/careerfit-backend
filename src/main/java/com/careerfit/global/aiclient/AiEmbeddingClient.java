package com.careerfit.global.aiclient;

import java.util.List;

import com.careerfit.global.aiclient.dto.AiResponse;
import com.careerfit.global.aiclient.dto.EmbedRequest;
import com.careerfit.global.aiclient.dto.EmbedResult;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * AI 서버의 좌표 계산 API 호출 (4-02). AI 서버는 계산만 하고, 저장은 백엔드(EmbeddingFillService)가 한다.
 */
@Slf4j
@Component
public class AiEmbeddingClient {

    /** 좌표 1개의 숫자 개수. DB vector(1024) 칸과 같다 */
    public static final int DIMENSION = 1024;

    private static final ParameterizedTypeReference<AiResponse<EmbedResult>> EMBED_RESPONSE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;

    public AiEmbeddingClient(@Qualifier("aiEmbeddingRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * 글자들 → 좌표들 (POST /embed). 보낸 순서 그대로 돌려준다.
     * - 보낸 글자가 잘못됐으면(4xx) RejectedException. 다시 보내도 똑같이 실패한다
     * - AI 서버가 꺼져 있거나 5xx · 이상한 응답이면 AI_FAILED. 나중에 다시 하면 된다
     */
    public List<float[]> embed(List<String> texts) {
        AiResponse<EmbedResult> response;
        try {
            response = restClient.post()
                    .uri("/embed")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new EmbedRequest(texts))
                    .retrieve()
                    .body(EMBED_RESPONSE);
        } catch (HttpClientErrorException e) {
            throw new RejectedException(e.getMessage());
        } catch (RestClientException e) {
            log.warn("AI 서버 좌표 계산 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        if (response == null || response.data() == null || !isValid(response.data().embeddings(), texts.size())) {
            log.warn("AI 서버 좌표 응답의 개수나 길이가 다름: 보낸 글자 {}개", texts.size());
            throw new BusinessException(ErrorCode.AI_FAILED);
        }
        return response.data().embeddings();
    }

    /** 개수가 다르면 좌표가 엉뚱한 줄에 들어가므로 저장 전에 막는다 */
    private static boolean isValid(List<float[]> embeddings, int expected) {
        return embeddings != null
                && embeddings.size() == expected
                && embeddings.stream().allMatch(e -> e != null && e.length == DIMENSION);
    }

    /** AI 서버가 보낸 글자를 받아 주지 않음 (4xx) */
    public static class RejectedException extends RuntimeException {

        public RejectedException(String message) {
            super(message);
        }
    }
}
