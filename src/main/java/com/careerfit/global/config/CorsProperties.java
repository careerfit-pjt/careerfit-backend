package com.careerfit.global.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml 의 careerfit.cors.* 값.
 * 화면(프론트) 서버가 API 서버와 다른 주소에서 뜨면 브라우저가 막으므로, 부를 수 있는 화면 주소를 적어 둔다.
 * 비어 있으면 서버가 뜰 때 바로 실패시킨다 (화면이 모든 요청에서 막히는 걸 늦게 알지 않게).
 */
@ConfigurationProperties(prefix = "careerfit.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of()
                : allowedOrigins.stream().map(String::strip).filter(origin -> !origin.isEmpty()).toList();
        if (allowedOrigins.isEmpty()) {
            throw new IllegalStateException("careerfit.cors.allowed-origins 에 화면 주소를 하나 이상 넣어 주세요.");
        }
        if (allowedOrigins.contains("*")) {
            throw new IllegalStateException("careerfit.cors.allowed-origins 에 * 은 쓸 수 없어요. 화면 주소를 적어 주세요.");
        }
    }
}
