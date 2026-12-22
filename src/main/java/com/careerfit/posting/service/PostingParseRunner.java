package com.careerfit.posting.service;

import java.util.Locale;

import com.careerfit.posting.dto.ParseMode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 서버를 켤 때 공고 다시 정리를 한 번 돌린다 (3-03). 데이터 적재(import-data) 뒤 이걸로 정리한다.
 * careerfit.posting-parse.run 을 줄 때만 동작한다. AI 서버(8000)를 먼저 켜 둘 것
 * <pre>
 * ./gradlew bootRun --args='--careerfit.posting-parse.run=pending'   # 새 공고 · 본문 바뀐 공고만
 * ./gradlew bootRun --args='--careerfit.posting-parse.run=all'       # 정리 규칙 고친 뒤 전부 다시
 * </pre>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "careerfit.posting-parse.run")
@Order(2)
public class PostingParseRunner implements ApplicationRunner {

    private final PostingParseService parseService;

    @Value("${careerfit.posting-parse.run}")
    private String mode;

    @Override
    public void run(ApplicationArguments args) {
        parseService.parse(ParseMode.valueOf(mode.trim().toUpperCase(Locale.ROOT)));
    }
}
