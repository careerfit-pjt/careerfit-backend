package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.careerfit.global.aiclient.AiEmbeddingClient;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.recommend.dto.EmbeddingScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진짜 DB(pgvector)에 좌표가 채워지는지 확인 (4-02). AI 서버는 가짜이고 회사 · 이력서도 가짜 값.
 * 테스트가 끝나면 롤백되어 DB 에 안 남는다.
 */
@SpringBootTest
@Transactional
class EmbeddingFillServiceTest {

    @Autowired
    EmbeddingFillService fillService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    AiEmbeddingClient aiClient;

    /** AI 서버로 보낸 글자 전부 */
    final List<String> sent = new ArrayList<>();

    Long userId;
    Long postingId;

    @BeforeEach
    void setUp() {
        aiAnswers(text -> {
        });
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, name, password_hash) VALUES ('embed-fill@test.careerfit', '가짜회원', 'x')
                RETURNING id
                """, Long.class);
        Long companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-4-02-C', '가짜회사') RETURNING id
                """, Long.class);
        postingId = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title, keywords)
                VALUES (?, 'TEST-4-02-1', 'https://example.com/test', '가짜 개발자 채용', 'Java, Spring')
                RETURNING id
                """, Long.class, companyId);
    }

    @Test
    void 부문과_요건을_채우고_숨긴_줄은_건너뛴다() {
        Long position = insertPosition("백엔드", true);
        Long hiddenPosition = insertPosition("예전 부문", false);
        Long requirement = insertRequirement(position, "가짜 요건 Java 3년", true);
        Long hiddenRequirement = insertRequirement(position, "가짜 예전 요건", false);

        fillService.fill(EmbeddingScope.POSTING);

        assertThat(firstNumber("positions", "embedding", "id", position))
                .isEqualTo(numberOf("가짜 개발자 채용\n백엔드\nJava, Spring"));
        assertThat(firstNumber("requirements", "embedding", "id", requirement)).isEqualTo(numberOf("가짜 요건 Java 3년"));
        assertThat(firstNumber("positions", "embedding", "id", hiddenPosition)).isNull();
        assertThat(firstNumber("requirements", "embedding", "id", hiddenRequirement)).isNull();
    }

    @Test
    void 이력서와_줄을_채우고_줄이_없는_이력서는_건너뛴다() {
        Long resume = insertResume("가짜 이력서");
        Long uploadedOnly = insertResume("PDF 만 올린 이력서");
        Long item = insertItem(resume, "가짜 인턴 2024.01 ~ 2024.06");
        insertItem(resume, "Java");

        fillService.fill(EmbeddingScope.RESUME);

        assertThat(firstNumber("resume_items", "embedding", "id", item)).isEqualTo(numberOf("가짜 인턴"));
        assertThat(firstNumber("resumes", "embedding", "id", resume)).isEqualTo(numberOf("가짜 인턴\nJava"));
        assertThat(firstNumber("resumes", "embedding", "id", uploadedOnly)).isNull();
    }

    @Test
    void 가입_폼은_직무_코드를_이름으로_바꿔_채운다() {
        insertProfile();

        fillService.fill(EmbeddingScope.PROFILE);

        assertThat(profileNumber()).isEqualTo(numberOf("백엔드/서버개발\nJava\n정보처리기사"));
    }

    @Test
    void 묶음보다_많아도_다_채우고_다시_돌리면_AI를_부르지_않는다() {
        Long resume = insertResume("가짜 이력서");
        for (int i = 0; i < EmbeddingFillService.BATCH_SIZE * 2 + 1; i++) {
            insertItem(resume, "가짜 줄 " + i);
        }

        fillService.fill(EmbeddingScope.RESUME);
        assertThat(emptyItems(resume)).isZero();

        sent.clear();
        fillService.fill(EmbeddingScope.RESUME);
        assertThat(sent).isEmpty();
    }

    @Test
    void 한_줄이_거절돼도_나머지는_채운다() {
        aiAnswers(text -> {
            if (text.equals("거절되는 줄")) {
                throw new AiEmbeddingClient.RejectedException("400");
            }
        });
        Long resume = insertResume("가짜 이력서");
        Long before = insertItem(resume, "앞줄");
        Long rejected = insertItem(resume, "거절되는 줄");
        Long blank = insertItem(resume, " ");
        Long after = insertItem(resume, "뒷줄");

        fillService.fill(EmbeddingScope.RESUME);

        assertThat(firstNumber("resume_items", "embedding", "id", before)).isEqualTo(numberOf("앞줄"));
        assertThat(firstNumber("resume_items", "embedding", "id", after)).isEqualTo(numberOf("뒷줄"));
        assertThat(firstNumber("resume_items", "embedding", "id", rejected)).isNull();
        assertThat(firstNumber("resume_items", "embedding", "id", blank)).isNull();
    }

    @Test
    void AI_서버가_꺼져_있으면_빈칸으로_남고_다음에_채워진다() {
        Long item = insertItem(insertResume("가짜 이력서"), "Java");
        given(aiClient.embed(anyList())).willThrow(new BusinessException(ErrorCode.AI_FAILED));

        assertThatThrownBy(() -> fillService.fill(EmbeddingScope.RESUME)).isInstanceOf(BusinessException.class);
        assertThat(firstNumber("resume_items", "embedding", "id", item)).isNull();

        aiAnswers(text -> {
        });
        fillService.fill(EmbeddingScope.RESUME);
        assertThat(firstNumber("resume_items", "embedding", "id", item)).isEqualTo(numberOf("Java"));
    }

    @Test
    void 계산하는_사이_폼을_다시_저장하면_예전_좌표를_넣지_않는다() {
        insertProfile();
        aiAnswers(text -> jdbc.update("""
                UPDATE user_profiles SET skills = '{Python}', updated_at = updated_at + interval '1 second'
                WHERE user_id = ?
                """, userId));

        fillService.fill(EmbeddingScope.PROFILE);
        assertThat(profileNumber()).isNull();

        aiAnswers(text -> {
        });
        fillService.fill(EmbeddingScope.PROFILE);
        assertThat(profileNumber()).isEqualTo(numberOf("백엔드/서버개발\nPython\n정보처리기사"));
    }

    @Test
    void 계산하는_사이_공고_제목이나_키워드가_바뀌면_예전_좌표를_넣지_않는다() {
        Long position = insertPosition("백엔드", true);
        aiAnswers(text -> jdbc.update("UPDATE job_postings SET title = '바뀐 제목' WHERE id = ?", postingId));
        fillService.fill(EmbeddingScope.POSTING);
        assertThat(firstNumber("positions", "embedding", "id", position)).isNull();

        aiAnswers(text -> jdbc.update("UPDATE job_postings SET keywords = NULL WHERE id = ?", postingId));
        fillService.fill(EmbeddingScope.POSTING);
        assertThat(firstNumber("positions", "embedding", "id", position)).isNull();

        aiAnswers(text -> {
        });
        fillService.fill(EmbeddingScope.POSTING);
        assertThat(firstNumber("positions", "embedding", "id", position)).isEqualTo(numberOf("바뀐 제목\n백엔드"));
    }

    // ───────── 도우미 ─────────

    /** 글자마다 다른 가짜 좌표를 준다. beforeAnswer 는 계산하는 사이 생기는 일을 흉내 낼 때 */
    private void aiAnswers(Consumer<String> beforeAnswer) {
        willAnswer(invocation -> {
            List<String> texts = invocation.getArgument(0);
            texts.forEach(beforeAnswer);
            sent.addAll(texts);
            return texts.stream().map(EmbeddingFillServiceTest::vectorOf).toList();
        }).given(aiClient).embed(anyList());
    }

    private static float[] vectorOf(String text) {
        float[] vector = new float[AiEmbeddingClient.DIMENSION];
        vector[0] = numberOf(text);
        vector[1] = 1;
        return vector;
    }

    private static Float numberOf(String text) {
        return (float) (text.hashCode() % 1000);
    }

    private Float firstNumber(String table, String column, String key, Long id) {
        String sql = "SELECT (" + column + "::real[])[1] FROM " + table + " WHERE " + key + " = ?";
        return jdbc.queryForObject(sql, Float.class, id);
    }

    private Float profileNumber() {
        return firstNumber("user_profiles", "profile_embedding", "user_id", userId);
    }

    private long emptyItems(Long resumeId) {
        return jdbc.queryForObject("SELECT count(*) FROM resume_items WHERE resume_id = ? AND embedding IS NULL",
                Long.class, resumeId);
    }

    private Long insertPosition(String name, boolean active) {
        return jdbc.queryForObject("INSERT INTO positions (job_posting_id, name, is_active) VALUES (?, ?, ?) RETURNING id",
                Long.class, postingId, name, active);
    }

    private Long insertRequirement(Long positionId, String content, boolean active) {
        return jdbc.queryForObject("""
                INSERT INTO requirements (position_id, type, content, is_active) VALUES (?, 'required', ?, ?) RETURNING id
                """, Long.class, positionId, content, active);
    }

    private Long insertResume(String title) {
        return jdbc.queryForObject("INSERT INTO resumes (user_id, title) VALUES (?, ?) RETURNING id",
                Long.class, userId, title);
    }

    private Long insertItem(Long resumeId, String content) {
        return jdbc.queryForObject("""
                INSERT INTO resume_items (resume_id, type, content) VALUES (?, 'skill', ?) RETURNING id
                """, Long.class, resumeId, content);
    }

    private void insertProfile() {
        jdbc.update("""
                INSERT INTO user_profiles (user_id, desired_roles, skills, certificates)
                VALUES (?, '{84}', '{Java}', '{정보처리기사}')
                """, userId);
    }
}
