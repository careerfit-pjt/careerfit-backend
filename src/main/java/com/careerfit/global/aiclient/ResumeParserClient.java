package com.careerfit.global.aiclient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * 이력서 PDF → 종류가 붙은 줄 (3-04). AI 서버 POST /resume/parse 를 부른다.
 * 업로드가 AI 서버 때문에 실패하면 안 되므로 예외를 던지지 않고, 실패는 FAILED 결과로 돌려준다.
 * AI 서버가 준 줄도 그대로 믿지 않고 이력서 수정(3-05)과 같은 규칙으로 다시 거른다.
 */
@Slf4j
@Component
public class ResumeParserClient {

    static final String AI_UNAVAILABLE = "ai_unavailable";
    static final int ITEMS_MAX = 200;      // ResumeRevisionRequest.ITEMS_MAX 와 같음
    static final int CONTENT_MAX = 2000;   // ResumeItemInput.CONTENT_MAX 와 같음
    private static final Set<String> TYPES = Set.of("career", "project", "skill", "certificate", "education");

    private final RestClient restClient;

    /**
     * 공용 aiRestClient 는 그대로 두고, 이 호출에만 시간 제한을 둔다.
     * 글자가 든 PDF 는 보통 1초 안쪽이지만, 스캔본은 AI 서버가 OCR 로 읽느라 수십 초 걸려서 60초까지 기다린다.
     * 업로드 요청 안에서 부르지만 트랜잭션 밖이라 기다리는 동안 DB 연결은 안 잡는다
     */
    public ResumeParserClient(RestClient aiRestClient,
                              @Value("${careerfit.ai-server.resume-parse.connect-timeout:3s}") Duration connectTimeout,
                              @Value("${careerfit.ai-server.resume-parse.read-timeout:60s}") Duration readTimeout) {
        // HTTP/1.1 고정: 기본값(HTTP/2)이면 'Upgrade: h2c' 를 붙여 보내는데, AI 서버(uvicorn)는 이걸 못 받아 본문(PDF)을 잃음
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build());
        factory.setReadTimeout(readTimeout);
        this.restClient = aiRestClient.mutate().requestFactory(factory).build();
    }

    public ResumeParseResult parse(byte[] pdf) {
        Envelope envelope;
        try {
            envelope = restClient.post()
                    .uri("/resume/parse")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form(pdf))
                    .retrieve()
                    .body(Envelope.class);
        } catch (RuntimeException e) {
            // 꺼짐 · 시간 초과 · 4xx/5xx · JSON 이 아닌 답
            log.warn("이력서 정리 실패: AI 서버 호출 오류 ({})", e.toString());
            return ResumeParseResult.failed(AI_UNAVAILABLE);
        }
        if (envelope == null || envelope.data() == null
                || !("rule_ok".equals(envelope.data().parseStatus()) || "failed".equals(envelope.data().parseStatus()))) {
            log.warn("이력서 정리 실패: AI 서버 답의 data.parse_status 가 rule_ok, failed 가 아님");
            return ResumeParseResult.failed(AI_UNAVAILABLE);
        }
        Data data = envelope.data();
        if (!"rule_ok".equals(data.parseStatus())) {
            String reason = data.reason() == null ? "failed" : data.reason();
            log.info("이력서 정리 실패: {}", reason);
            return ResumeParseResult.failed(reason);
        }
        List<ResumeParseResult.Item> items = clean(data.items());
        // ocr 칸이 없는 AI 서버(#27 전)는 false 로 본다
        return items.isEmpty()
                ? ResumeParseResult.failed("no_items")
                : ResumeParseResult.ok(items, Boolean.TRUE.equals(data.ocr()));
    }

    /** 종류가 5개 중 하나가 아니거나, 비었거나, 2,000자를 넘거나, \u0000 이 든 줄은 버리고 200줄까지만 */
    static List<ResumeParseResult.Item> clean(List<Item> items) {
        if (items == null) {
            return List.of();
        }
        List<ResumeParseResult.Item> cleaned = items.stream()
                .filter(item -> item != null && item.type() != null && TYPES.contains(item.type()))
                .filter(item -> item.content() != null && !item.content().isBlank())
                .map(item -> new ResumeParseResult.Item(item.type(), item.content().strip()))
                .filter(item -> item.content().codePointCount(0, item.content().length()) <= CONTENT_MAX)
                .filter(item -> item.content().indexOf('\u0000') < 0)
                .limit(ITEMS_MAX)
                .toList();
        if (cleaned.size() < Math.min(items.size(), ITEMS_MAX)) {
            log.warn("이력서 정리: AI 서버가 준 줄 {}개 중 {}개를 규칙에 안 맞아 버림",
                    items.size(), Math.min(items.size(), ITEMS_MAX) - cleaned.size());
        }
        return cleaned;
    }

    private static MultiValueMap<String, Object> form(byte[] pdf) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        // 파일 이름이 있어야 FastAPI 가 파일(UploadFile)로 받음. 회원이 올린 이름은 보내지 않음
        form.add("file", new ByteArrayResource(pdf) {
            @Override
            public String getFilename() {
                return "resume.pdf";
            }
        });
        return form;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(Data data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(@JsonProperty("parse_status") String parseStatus, String reason, List<Item> items, Boolean ocr) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(String type, String content) {
    }
}
