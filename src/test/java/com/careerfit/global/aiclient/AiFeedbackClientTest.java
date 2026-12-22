package com.careerfit.global.aiclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import com.careerfit.global.aiclient.dto.FeedbackRequest;
import com.careerfit.global.aiclient.dto.FeedbackRequest.CoverLetterText;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** AI 서버 없이 가짜 응답으로 첨삭 요청 · 응답 모양 확인 (6-05) */
class AiFeedbackClientTest {

    static final FeedbackRequest REQUEST = new FeedbackRequest("백엔드 개발자",
            List.of(new Line(801L, "required", "Java 경력 3년 이상")),
            List.of(new Line(71L, "career", "가나소프트 백엔드 개발 2년"), new Line(null, "skill", "Java")),
            new CoverLetterText("지원 동기", "저는 백엔드 개발자로서..."));

    MockRestServiceServer server;
    AiFeedbackClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ai.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AiFeedbackClient(builder.build());
    }

    @Test
    void 요건_이력서_줄_자소서를_snake_case로_보내고_첨삭_글을_받는다() {
        server.expect(requestTo("http://ai.test/cover-letters/feedback"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"position_name": "백엔드 개발자",
                         "requirements": [{"id": 801, "type": "required", "content": "Java 경력 3년 이상"}],
                         "resume_items": [{"id": 71, "type": "career", "content": "가나소프트 백엔드 개발 2년"},
                                          {"id": null, "type": "skill", "content": "Java"}],
                         "cover_letter": {"title": "지원 동기", "content": "저는 백엔드 개발자로서..."}}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("{\"data\": {\"feedback\": \"\\n좋은 점\\n경력이 잘 드러나요.\\n\"}}",
                        MediaType.APPLICATION_JSON));

        assertThat(client.feedback(REQUEST)).isEqualTo("좋은 점\n경력이 잘 드러나요.");
        server.verify();
    }

    /** 글이 비었음 / 공백뿐 / null / feedback 없음 / data 없음 */
    @ParameterizedTest
    @ValueSource(strings = {"{\"data\": {\"feedback\": \"\"}}", "{\"data\": {\"feedback\": \" \\n \"}}",
            "{\"data\": {\"feedback\": null}}", "{\"data\": {}}", "{}"})
    void 첨삭_글이_없으면_AI_FAILED(String body) {
        server.expect(requestTo("http://ai.test/cover-letters/feedback"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertAiFailed();
    }

    @Test
    void AI_서버가_4xx_5xx면_AI_FAILED() {
        server.expect(requestTo("http://ai.test/cover-letters/feedback")).andRespond(withServerError());
        assertAiFailed();

        server.reset();
        server.expect(requestTo("http://ai.test/cover-letters/feedback"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT));
        assertAiFailed();
    }

    private void assertAiFailed() {
        assertThatThrownBy(() -> client.feedback(REQUEST))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_FAILED));
    }
}
