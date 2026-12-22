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

    @Bean
    public RestClient aiRestClient(@Value("${careerfit.ai-server.url}") String baseUrl) {
        // 자바 기본 HttpClient 는 http:// 에 HTTP/2 업그레이드(h2c)를 시도하는데,
        // AI 서버(uvicorn)는 그 요청의 본문을 버려서 400 이 난다 → HTTP/1.1 로 고정 (3-03)
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(30));
        return RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }
}
