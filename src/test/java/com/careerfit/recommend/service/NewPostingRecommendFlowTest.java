package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import com.careerfit.global.aiclient.AiEmbeddingClient;
import com.careerfit.global.aiclient.AiPostingClient;
import com.careerfit.global.aiclient.dto.RequirementSplitResult;
import com.careerfit.global.aiclient.dto.RequirementSplitResult.PositionResult;
import com.careerfit.notification.repository.NotificationQueryRepository;
import com.careerfit.posting.service.PostingParseService;
import com.careerfit.recommend.dto.EmbeddingScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 새 공고를 정리하면 좌표 채우기 → 채점 → 추천 줄 → 알림까지 이어지는지 (5-05 완료 조건).
 * 뒤에서 도는 스레드가 봐야 해서 커밋하고 끝나면 지운다. 좌표 채우기는 이 테스트의 공고만 채우는 가짜라 다른 줄은 건드리지 않는다.
 */
@SpringBootTest
class NewPostingRecommendFlowTest {

    static final String ROLE = "TEST-ROLE-5-05";

    @Autowired
    PostingParseService parseService;
    @Autowired
    NotificationQueryRepository notifications;
    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    AiPostingClient postingClient;
    @MockitoBean
    EmbeddingFillService fillService;

    Long userId;
    Long postingId;

    @BeforeEach
    void setUp() {
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, name, password_hash) VALUES ('new-posting-flow@test.careerfit', '가짜회원', 'x')
                RETURNING id
                """, Long.class);
        jdbc.update("""
                INSERT INTO user_profiles (user_id, desired_roles, profile_embedding) VALUES (?, ARRAY[?], CAST(? AS vector))
                """, userId, ROLE, vector(1.0));
        Long companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-5-05-FLOW', '가짜회사') RETURNING id
                """, Long.class);
        postingId = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title, min_years, job_codes, raw_content)
                VALUES (?, 'TEST-5-05-FLOW', 'https://example.com/test', '가짜 공고', 0, ARRAY[?], '가짜 본문') RETURNING id
                """, Long.class, companyId, ROLE);
        given(postingClient.splitRequirements(any(), any())).willReturn(new RequirementSplitResult("rule_ok", null,
                List.of(new PositionResult("백엔드", null, List.of(), List.of()))));
        // 가입 폼 기준 부문 유사도 0.70 → 100점
        willAnswer(invocation -> jdbc.update(
                "UPDATE positions SET embedding = CAST(? AS vector) WHERE job_posting_id = ?", vector(0.70), postingId))
                .given(fillService).fill(EmbeddingScope.POSTING);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM job_postings WHERE external_id = 'TEST-5-05-FLOW'");
        jdbc.update("DELETE FROM companies WHERE saramin_company_id = 'TEST-5-05-FLOW'");
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
    }

    @Test
    void 새_공고를_정리하면_추천_줄과_알림이_생긴다() throws Exception {
        parseService.reparse(postingId);

        waitForAlert();
        assertThat(jdbc.queryForObject("SELECT score FROM recommendations WHERE user_id = ?", Double.class, userId))
                .isEqualTo(100.0);
    }

    @Test
    void 다시_계산이_먼저_돌아도_알림이_온다() throws Exception {
        // 부문이 저장된 뒤 배치보다 먼저 5-01 이 저장하고, 회원이 모두 읽음까지 누른 상황
        willAnswer(invocation -> {
            jdbc.update("UPDATE positions SET embedding = CAST(? AS vector) WHERE job_posting_id = ?",
                    vector(0.70), postingId);
            jdbc.update("""
                    INSERT INTO recommendations (user_id, position_id, score, reason)
                    SELECT ?, id, 100, 'recalculated' FROM positions WHERE job_posting_id = ?
                    """, userId, postingId);
            notifications.markAllRead(userId);
            return null;
        }).given(fillService).fill(EmbeddingScope.POSTING);

        parseService.reparse(postingId);

        waitForAlert();
    }

    private void waitForAlert() throws InterruptedException {
        Instant limit = Instant.now().plus(Duration.ofSeconds(5));
        while (notifications.countUnread(userId).orElseThrow() == 0 && Instant.now().isBefore(limit)) {
            Thread.sleep(50);
        }
        assertThat(notifications.countUnread(userId)).contains(1L);
    }

    /** 첫 번째 축 (1, 0, 0, ...) 과의 유사도가 similarity 인 길이 1 좌표 */
    private static String vector(double similarity) {
        return IntStream.range(0, AiEmbeddingClient.DIMENSION)
                .mapToObj(i -> String.format(Locale.ROOT, "%.8f",
                        i == 0 ? similarity : i == 1 ? Math.sqrt(1 - similarity * similarity) : 0))
                .toList().toString();
    }
}
