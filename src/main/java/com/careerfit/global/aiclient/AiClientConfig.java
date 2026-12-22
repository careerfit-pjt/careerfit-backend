package com.careerfit.global.aiclient;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Python AI 서버(/embed, /resume/parse, /posting/parse, /ocr, /analyze, /feedback) 호출용.
 * Python 호출은 이 패키지에서만 한다.
 */
@Configuration
public class AiClientConfig {

    /** 규칙으로 바로 계산하는 API (공고 정리 등) */
    @Bean
    public RestClient aiRestClient(@Value("${careerfit.ai-server.url}") String baseUrl) {
        return restClient(baseUrl, Duration.ofSeconds(30));
    }

    /**
     * 좌표 계산 API (4-02). AI 서버가 뜬 뒤 첫 요청은 모델을 불러오느라 오래 걸려서 넉넉하게 기다린다.
     * 화면 요청과 따로 뒤에서 부르므로 오래 기다려도 회원은 기다리지 않는다
     */
    @Bean
    public RestClient aiEmbeddingRestClient(@Value("${careerfit.ai-server.url}") String baseUrl) {
        return restClient(baseUrl, Duration.ofSeconds(120));
    }

    /**
     * LLM 을 부르는 API (6-02 요건별 판정 등). 보통 10~30초 걸리지만, AI 서버가 다시 부르면
     * 최대 183초(60초 × 3번 + 쉬는 시간 3초)까지 걸려서 그보다 길게 기다린다
     */
    @Bean
    public RestClient aiLlmRestClient(@Value("${careerfit.ai-server.url}") String baseUrl) {
        return restClient(baseUrl, Duration.ofSeconds(200));
    }

    private static RestClient restClient(String baseUrl, Duration readTimeout) {
        // 자바 기본 HttpClient 는 http:// 에 HTTP/2 업그레이드(h2c)를 시도하는데,
        // AI 서버(uvicorn)는 그 요청의 본문을 버려서 400 이 난다 → HTTP/1.1 로 고정 (3-03)
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }
}
