package com.careerfit.global.aiclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

/** 이력서 정리 대기 시간이 설정대로 60초인지 (스캔본 OCR 이 수십 초 걸림) */
@SpringBootTest
class ResumeParseTimeoutTest {

    @Value("${careerfit.ai-server.resume-parse.read-timeout}")
    Duration readTimeout;

    @Test
    void 이력서_정리는_60초까지_기다린다() {
        assertThat(readTimeout).isEqualTo(Duration.ofSeconds(60));
    }
}
