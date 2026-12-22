package com.careerfit.global.aiclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import com.careerfit.global.aiclient.dto.InterviewQuestionRequest;
import com.careerfit.global.aiclient.dto.InterviewQuestionRequest.JudgedRequirement;
import com.careerfit.global.aiclient.dto.VerdictRequest;
import com.careerfit.global.aiclient.dto.VerdictRequest.Line;
import com.careerfit.global.aiclient.dto.VerdictResult.Verdict;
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

/** AI 서버 없이 가짜 응답으로 요청 · 응답 모양 확인 (6-02 판정, 6-03 면접 질문) */
class AiAnalysisClientTest {

    static final VerdictRequest REQUEST = new VerdictRequest("백엔드 개발자",
            List.of(new Line(801L, "required", "Java 경력 3년 이상"), new Line(802L, "preferred", "AWS 경험")),
            List.of(new Line(71L, "career", "가나소프트 백엔드 개발 2년")));

    MockRestServiceServer server;
    AiAnalysisClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ai.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AiAnalysisClient(builder.build());
    }

    @Test
    void 요건과_이력서_줄을_snake_case로_보내고_판정을_받는다() {
        server.expect(requestTo("http://ai.test/analyses/verdicts"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"position_name": "백엔드 개발자",
                         "requirements": [{"id": 801, "type": "required", "content": "Java 경력 3년 이상"},
                                          {"id": 802, "type": "preferred", "content": "AWS 경험"}],
                         "resume_items": [{"id": 71, "type": "career", "content": "가나소프트 백엔드 개발 2년"}]}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"data": {"items": [
                          {"requirement_id": 801, "verdict": "partial", "resume_item_id": 71, "reason": "1년 모자람", "checkable": true},
                          {"requirement_id": 802, "verdict": "unmet", "resume_item_id": null, "reason": "성격은 알 수 없음", "checkable": false}]}}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.judge(REQUEST)).containsExactly(
                new Verdict(801L, "partial", 71L, "1년 모자람", true),
                new Verdict(802L, "unmet", null, "성격은 알 수 없음", false));
        server.verify();
    }

    /** 요건이 빠짐 / 두 번 옴 / 안 보낸 요건 / 안 보낸 이력서 줄 / 모르는 판정 / checkable 없음 / 빈 응답 */
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"data\": {\"items\": [" + V801 + "]}}",
            "{\"data\": {\"items\": [" + V801 + "," + V801 + "," + V802 + "]}}",
            "{\"data\": {\"items\": [" + V801 + "," + V802 + ","
                    + "{\"requirement_id\": 999, \"verdict\": \"met\", \"resume_item_id\": null, \"reason\": \"-\", \"checkable\": true}]}}",
            "{\"data\": {\"items\": [" + V801 + ","
                    + "{\"requirement_id\": 802, \"verdict\": \"met\", \"resume_item_id\": 999, \"reason\": \"-\", \"checkable\": true}]}}",
            "{\"data\": {\"items\": [" + V801 + ","
                    + "{\"requirement_id\": 802, \"verdict\": \"maybe\", \"resume_item_id\": null, \"reason\": \"-\", \"checkable\": true}]}}",
            "{\"data\": {\"items\": [" + V801 + ","
                    + "{\"requirement_id\": 802, \"verdict\": \"unmet\", \"resume_item_id\": null, \"reason\": \"-\"}]}}",
            "{\"data\": {}}",
            "{}"
    })
    void 요건당_판정_1개가_아니면_AI_FAILED(String body) {
        server.expect(requestTo("http://ai.test/analyses/verdicts"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertAiFailed(client);
    }

    static final String V801 =
            "{\"requirement_id\": 801, \"verdict\": \"met\", \"resume_item_id\": 71, \"reason\": \"경력 있음\", \"checkable\": true}";
    static final String V802 =
            "{\"requirement_id\": 802, \"verdict\": \"unmet\", \"resume_item_id\": null, \"reason\": \"경험 없음\", \"checkable\": true}";

    @Test
    void AI_서버가_502이면_AI_FAILED() {
        server.expect(requestTo("http://ai.test/analyses/verdicts")).andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertAiFailed(client);
    }

    @Test
    void AI_서버가_꺼져_있으면_AI_FAILED() {
        assertAiFailed(new AiAnalysisClient(RestClient.builder().baseUrl("http://127.0.0.1:1").build()));
    }

    static final InterviewQuestionRequest QUESTION_REQUEST = new InterviewQuestionRequest("백엔드 개발자",
            List.of(new JudgedRequirement("required", "Java 경력 3년 이상", "partial", "1년 모자람")),
            List.of(new Line(71L, "career", "가나소프트 백엔드 개발 2년")));

    @Test
    void 판정이_붙은_요건을_보내고_면접_질문을_받는다() {
        server.expect(requestTo("http://ai.test/analyses/interview-questions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"position_name": "백엔드 개발자",
                         "requirements": [{"type": "required", "content": "Java 경력 3년 이상",
                                           "verdict": "partial", "reason": "1년 모자람"}],
                         "resume_items": [{"id": 71, "type": "career", "content": "가나소프트 백엔드 개발 2년"}]}
                        """, JsonCompareMode.STRICT))
                .andRespond(withSuccess("{\"data\": {\"questions\": [\"첫 질문?\", \"둘째 질문?\"]}}",
                        MediaType.APPLICATION_JSON));

        assertThat(client.interviewQuestions(QUESTION_REQUEST)).containsExactly("첫 질문?", "둘째 질문?");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"data\": {\"questions\": []}}", "{\"data\": {\"questions\": [\"질문?\", \" \"]}}",
            "{\"data\": {}}", "{}"})
    void 면접_질문이_비어_있으면_AI_FAILED(String body) {
        server.expect(requestTo("http://ai.test/analyses/interview-questions"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.interviewQuestions(QUESTION_REQUEST))
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.AI_FAILED);
    }

    private static void assertAiFailed(AiAnalysisClient client) {
        assertThatThrownBy(() -> client.judge(REQUEST))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.AI_FAILED);
    }
}
