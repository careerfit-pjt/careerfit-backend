package com.careerfit.global.aiclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Collections;
import java.util.List;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** AI 서버 없이 가짜 응답으로 요청 · 응답 모양 확인 (4-02) */
class AiEmbeddingClientTest {

    MockRestServiceServer server;
    AiEmbeddingClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ai.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AiEmbeddingClient(builder.build());
    }

    @Test
    void 글자들을_보내고_같은_순서로_좌표를_받는다() {
        server.expect(requestTo("http://ai.test/embed"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"texts": ["Java", "정보처리기사"]}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess(body(vector("0.25", 1024), vector("-0.5", 1024)), MediaType.APPLICATION_JSON));

        List<float[]> embeddings = client.embed(List.of("Java", "정보처리기사"));

        assertThat(embeddings).hasSize(2);
        assertThat(embeddings.get(0)).hasSize(1024).startsWith(0.25f);
        assertThat(embeddings.get(1)).startsWith(-0.5f);
        server.verify();
    }

    @Test
    void 좌표_개수나_길이가_다르면_AI_FAILED() {
        server.expect(requestTo("http://ai.test/embed"))
                .andRespond(withSuccess(body(vector("0.1", 1024)), MediaType.APPLICATION_JSON));
        assertAiFailed(() -> client.embed(List.of("하나", "둘")));

        server.reset();
        server.expect(requestTo("http://ai.test/embed"))
                .andRespond(withSuccess(body(vector("0.1", 3)), MediaType.APPLICATION_JSON));
        assertAiFailed(() -> client.embed(List.of("하나")));
    }

    @Test
    void 글자가_잘못되면_Rejected_서버_문제면_AI_FAILED() {
        server.expect(requestTo("http://ai.test/embed")).andRespond(withBadRequest());
        assertThatThrownBy(() -> client.embed(List.of(" "))).isInstanceOf(AiEmbeddingClient.RejectedException.class);

        server.reset();
        server.expect(requestTo("http://ai.test/embed")).andRespond(withServerError());
        assertAiFailed(() -> client.embed(List.of("하나")));
    }

    @Test
    void AI_서버가_꺼져_있으면_AI_FAILED() {
        AiEmbeddingClient offline = new AiEmbeddingClient(RestClient.builder().baseUrl("http://127.0.0.1:1").build());

        assertAiFailed(() -> offline.embed(List.of("하나")));
    }

    private static void assertAiFailed(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.AI_FAILED);
    }

    private static String body(String... vectors) {
        return """
                {"data": {"model": "BAAI/bge-m3", "dimension": 1024, "embeddings": [%s]}}
                """.formatted(String.join(",", vectors));
    }

    private static String vector(String value, int size) {
        return "[" + String.join(",", Collections.nCopies(size, value)) + "]";
    }
}
