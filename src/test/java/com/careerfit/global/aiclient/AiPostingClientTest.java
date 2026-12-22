package com.careerfit.global.aiclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.careerfit.global.aiclient.dto.RequirementSplitResult;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * AI 서버 없이 가짜 응답으로 요청 · 응답 모양 확인 (3-03)
 */
class AiPostingClientTest {

    MockRestServiceServer server;
    AiPostingClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ai.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AiPostingClient(builder.build());
    }

    @Test
    void 제목과_본문을_snake_case로_보내고_부문별_요건을_받는다() {
        server.expect(requestTo("http://ai.test/postings/requirements"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"title": "백엔드 개발자", "raw_content": "자격요건\\n- Java 3년"}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"data": {"parse_status": "rule_ok", "reason": null, "positions": [
                          {"name": "백엔드 개발자", "location": null, "warnings": [],
                           "requirements": [{"type": "required", "content": "Java 3년"}],
                           "extra": "모르는 칸은 무시"}
                        ]}}
                        """, MediaType.APPLICATION_JSON));

        RequirementSplitResult result = client.splitRequirements("백엔드 개발자", "자격요건\n- Java 3년");

        assertThat(result.parseStatus()).isEqualTo("rule_ok");
        assertThat(result.positions()).hasSize(1);
        assertThat(result.positions().getFirst().requirements().getFirst().content()).isEqualTo("Java 3년");
        server.verify();
    }

    @Test
    void 본문이_null이어도_그대로_보낸다() {
        server.expect(requestTo("http://ai.test/postings/requirements"))
                .andExpect(content().json("""
                        {"title": "이미지 공고", "raw_content": null}
                        """))
                .andRespond(withSuccess("""
                        {"data": {"parse_status": "failed", "reason": "empty_body",
                          "positions": [{"name": "이미지 공고", "location": null, "warnings": [], "requirements": []}]}}
                        """, MediaType.APPLICATION_JSON));

        RequirementSplitResult result = client.splitRequirements("이미지 공고", null);

        assertThat(result.parseStatus()).isEqualTo("failed");
        assertThat(result.reason()).isEqualTo("empty_body");
    }

    @Test
    void AI_서버가_500이면_AI_FAILED() {
        server.expect(requestTo("http://ai.test/postings/requirements")).andRespond(withServerError());

        assertThatThrownBy(() -> client.splitRequirements("제목", "본문"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.AI_FAILED);
    }

    @Test
    void data가_없으면_AI_FAILED() {
        server.expect(requestTo("http://ai.test/postings/requirements"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.splitRequirements("제목", "본문"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.AI_FAILED);
    }

    @Test
    void AI_서버가_꺼져_있으면_AI_FAILED() {
        AiPostingClient offline = new AiPostingClient(RestClient.builder().baseUrl("http://127.0.0.1:1").build());

        assertThatThrownBy(() -> offline.splitRequirements("제목", "본문"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.AI_FAILED);
    }
}
