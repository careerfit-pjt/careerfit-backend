package com.careerfit.global.aiclient;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Python AI 서버(/embed, /resume/parse, /posting/parse, /ocr, /analyze, /feedback) 호출용.
 * Python 호출은 이 패키지에서만 한다.
 */
@Configuration
public class AiClientConfig {

    @Bean
    public RestClient aiRestClient(@Value("${careerfit.ai-server.url}") String baseUrl) {
        return RestClient.builder().baseUrl(baseUrl).build();
    }
}
