package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import com.careerfit.global.aiclient.AiEmbeddingClient;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.recommend.dto.PositionScore;
import com.careerfit.recommend.dto.ScoringResult;
import com.careerfit.recommend.dto.ScoringResult.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진짜 DB(pgvector)로 채점해 본다 (4-03). AI 서버는 가짜이고 회사 · 공고 · 이력서도 가짜 값.
 * 회원 좌표를 첫 번째 축에 두고, 부문 · 요건 좌표는 회원과의 유사도를 정해서 만든다.
 * 직무 코드를 코드표에 없는 값으로 써서, 로컬 DB 에 있는 다른 공고와 섞이지 않는다.
 */
@SpringBootTest
@Transactional
class ScoringServiceTest {

    static final String ROLE = "TEST-ROLE";
    static final String GANGNAM = "101010", SEOUL = "101000", SEOCHO = "101150", BUSAN = "106000";

    @Autowired
    ScoringService scoringService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    AiEmbeddingClient aiClient;

    Long userId;
    Long companyId;
    int postingCount;

    @BeforeEach
    void setUp() {
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, name, password_hash) VALUES ('scoring@test.careerfit', '가짜회원', 'x')
                RETURNING id
                """, Long.class);
        jdbc.update("""
                INSERT INTO user_profiles (user_id, desired_roles, desired_regions, career_years, education_level,
                                           skills, certificates, profile_embedding)
                VALUES (?, ARRAY[?], ARRAY[?], 0, '대졸', '{Java}', '{SQLD}', CAST(? AS vector))
                """, userId, ROLE, GANGNAM, vector(1.0));
        companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-4-03-C', '가짜회사') RETURNING id
                """, Long.class);
    }

    // ───────── 합치기 ─────────

    @Test
    void 대표_이력서로_부문별_점수가_높은_순으로_나온다() {
        Long resume = insertPrimaryResume(true);
        Long low = insertPosition(insertPosting(), 0.50);
        Long high = insertPosition(insertPosting(), 0.58);
        Long withRequirement = insertPosition(insertPosting(), 0.50);
        insertRequirement(withRequirement, "required", 0.52);

        ScoringResult result = scoringService.scoreAll(userId);

        assertThat(result.status()).isEqualTo(Status.SCORED);
        assertThat(result.resumeId()).isEqualTo(resume);
        assertThat(result.pendingPositionIds()).doesNotContain(low, high, withRequirement);
        // 부문 0.50 → 50점, 0.58 → 90점, 요건 0.52 → 80점과 반씩 → 65점
        assertThat(result.scores()).filteredOn(s -> List.of(low, high, withRequirement).contains(s.positionId()))
                .extracting(PositionScore::positionId, s -> s.score().doubleValue())
                .containsExactly(
                        tuple(high, 90.0),
                        tuple(withRequirement, 65.0),
                        tuple(low, 50.0));
        verify(aiClient, never()).embed(anyList());
    }

    @Test
    void 요건은_가장_비슷한_이력서_줄과_비교하고_숨긴_요건은_빼고_계산한다() {
        Long resume = insertPrimaryResume(true);
        insertItem(resume, vector(-1.0));   // 전혀 안 비슷한 줄이 있어도 점수가 내려가지 않는다
        Long position = insertPosition(insertPosting(), 0.50);
        insertRequirement(position, "required", 0.54);
        Long hidden = insertRequirement(position, "required", 0.10);
        jdbc.update("UPDATE requirements SET is_active = FALSE WHERE id = ?", hidden);

        assertThat(scoreOf(position)).isEqualTo(75.0);
    }

    @Test
    void 정해진_부문만_채점해도_전체를_채점할_때와_점수가_같다() {
        insertPrimaryResume(true);
        Long wanted = insertPosition(insertPosting(), 0.53);
        insertRequirement(wanted, "duty", 0.49);
        Long other = insertPosition(insertPosting(), 0.55);
        Long notMatching = insertPosition(insertPosting("location_codes", new String[]{BUSAN}), 0.55);

        ScoringResult result = scoringService.scorePositions(userId, List.of(wanted, notMatching));

        assertThat(result.scores()).extracting(PositionScore::positionId).containsExactly(wanted).doesNotContain(other);
        assertThat(result.scores().getFirst().score().doubleValue()).isEqualTo(scoreOf(wanted));
        assertThat(scoringService.scorePositions(userId, List.of()).scores()).isEmpty();
    }

    @Test
    void 추천_최저_점수는_50점부터다() {
        insertPrimaryResume(true);
        Long enough = insertPosition(insertPosting(), 0.51);
        Long notEnough = insertPosition(insertPosting(), 0.49);

        assertThat(scoringService.scorePositions(userId, List.of(enough, notEnough)).scores())
                .extracting(PositionScore::isRecommended).containsExactly(true, false);
        assertThat(new PositionScore(1, new BigDecimal("50.00")).isRecommended()).isTrue();
        assertThat(new PositionScore(1, new BigDecimal("49.99")).isRecommended()).isFalse();
    }

    // ───────── 가입 폼으로 계산 ─────────

    @Test
    void 대표_이력서가_없으면_폼_좌표와_태그로_계산한다() {
        given(aiClient.embed(List.of("Java", "SQLD"))).willReturn(List.of(floats(1.0), floats(-1.0)));
        Long position = insertPosition(insertPosting(), 0.575);
        insertRequirement(position, "required", 0.52);

        ScoringResult result = scoringService.scorePositions(userId, List.of(position));

        assertThat(result.resumeId()).isNull();
        // 부문 0.575 → 50점, 요건 0.52 → 100점
        assertThat(result.scores().getFirst().score().doubleValue()).isEqualTo(75.0);
    }

    @Test
    void 비교할_요건이_없으면_AI_서버를_부르지_않고_꺼져_있으면_AI_FAILED() {
        given(aiClient.embed(anyList())).willThrow(new BusinessException(ErrorCode.AI_FAILED));
        Long withoutRequirement = insertPosition(insertPosting(), 0.575);
        Long withRequirement = insertPosition(insertPosting(), 0.575);
        insertRequirement(withRequirement, "required", 0.5);

        assertThat(scoringService.scorePositions(userId, List.of(withoutRequirement)).scores()).hasSize(1);
        assertThatThrownBy(() -> scoringService.scorePositions(userId, List.of(withRequirement)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void 대표_이력서에_정리된_줄이_없으면_폼으로_계산한다() {
        insertPrimaryResume(false);
        Long position = insertPosition(insertPosting(), 0.575);

        ScoringResult result = scoringService.scorePositions(userId, List.of(position));

        assertThat(result.status()).isEqualTo(Status.SCORED);
        assertThat(result.resumeId()).isNull();
        assertThat(result.scores()).hasSize(1);
    }

    // ───────── 채점할 수 없을 때 ─────────

    @Test
    void 가입_폼이_없으면_NO_PROFILE() {
        jdbc.update("DELETE FROM user_profiles WHERE user_id = ?", userId);
        insertPrimaryResume(true);

        assertThat(scoringService.scoreAll(userId).status()).isEqualTo(Status.NO_PROFILE);
    }

    @Test
    void 회원_좌표가_덜_채워졌으면_EMBEDDING_PENDING() {
        Long resume = insertPrimaryResume(true);
        insertItem(resume, null);
        assertThat(scoringService.scoreAll(userId).status()).isEqualTo(Status.EMBEDDING_PENDING);

        jdbc.update("UPDATE users SET primary_resume_id = NULL WHERE id = ?", userId);
        jdbc.update("UPDATE user_profiles SET profile_embedding = NULL WHERE user_id = ?", userId);
        assertThat(scoringService.scoreAll(userId).status()).isEqualTo(Status.EMBEDDING_PENDING);
    }

    @Test
    void 부문이나_요건_좌표가_덜_채워진_부문은_채점하지_않고_따로_알려_준다() {
        insertPrimaryResume(true);
        Long ready = insertPosition(insertPosting(), 0.55);
        Long noEmbedding = insertPosition(insertPosting(), null);
        Long requirementPending = insertPosition(insertPosting(), 0.55);
        insertRequirement(requirementPending, "required", 0.5);
        insertRequirement(requirementPending, "duty", null);
        Long pendingButNotMatching = insertPosition(insertPosting("status", "closed"), null);

        ScoringResult result = scoringService.scorePositions(userId,
                List.of(ready, noEmbedding, requirementPending, pendingButNotMatching));

        assertThat(result.scores()).extracting(PositionScore::positionId).containsExactly(ready);
        assertThat(result.pendingPositionIds()).containsExactly(noEmbedding, requirementPending);
        assertThat(scoringService.scoreAll(userId).pendingPositionIds())
                .contains(noEmbedding, requirementPending).doesNotContain(ready, pendingButNotMatching);
    }

    // ───────── 조건 거르기 ─────────

    @Test
    void 마감된_공고와_숨긴_부문은_빠진다() {
        assertThat(matches("status", "closed")).isFalse();

        Long hidden = insertPosition(insertPosting(), 0.55);
        jdbc.update("UPDATE positions SET is_active = FALSE WHERE id = ?", hidden);
        assertThat(isScored(hidden)).isFalse();
    }

    @Test
    void 직무는_하나라도_겹치면_통과하고_공고에_값이_없으면_거르지_않는다() {
        assertThat(matches("job_codes", new String[]{"다른직무", ROLE})).isTrue();
        assertThat(matches("job_codes", new String[]{"다른직무"})).isFalse();
        assertThat(matches("job_codes", new String[]{})).isTrue();
    }

    @Test
    void 구를_고르면_그_구와_시_전체_공고만_통과한다() {
        assertThat(matches("location_codes", new String[]{SEOUL, GANGNAM})).isTrue();
        assertThat(matches("location_codes", new String[]{SEOUL})).isTrue();           // 서울 전체
        assertThat(matches("location_codes", new String[]{SEOUL, SEOCHO})).isFalse();  // 서울이지만 다른 구
        assertThat(matches("location_codes", new String[]{BUSAN})).isFalse();
    }

    @Test
    void 시_전체를_고르면_그_시의_모든_구가_통과한다() {
        jdbc.update("UPDATE user_profiles SET desired_regions = ARRAY[?] WHERE user_id = ?", SEOUL, userId);

        assertThat(matches("location_codes", new String[]{SEOUL, SEOCHO})).isTrue();
        assertThat(matches("location_codes", new String[]{BUSAN})).isFalse();
    }

    @Test
    void 신입은_연차가_0부터인_공고만_통과하고_연차가_빈_공고는_빠진다() {
        assertThat(matchesYears(0, null)).isTrue();
        assertThat(matchesYears(0, 0)).isTrue();
        assertThat(matchesYears(1, 3)).isFalse();
        assertThat(matchesYears(null, null)).isFalse();
    }

    @Test
    void 경력은_연차_범위_안이어야_하고_연차가_빈_공고도_통과한다() {
        jdbc.update("UPDATE user_profiles SET career_years = 3 WHERE user_id = ?", userId);

        assertThat(matchesYears(3, 5)).isTrue();
        assertThat(matchesYears(1, 3)).isTrue();
        assertThat(matchesYears(0, null)).isTrue();
        assertThat(matchesYears(null, null)).isTrue();
        assertThat(matchesYears(0, 0)).isFalse();
        assertThat(matchesYears(5, null)).isFalse();
        assertThat(matchesYears(1, 2)).isFalse();
    }

    @Test
    void 학력은_회원보다_높은_조건만_빠진다() {
        assertThat(matches("education_code", "대졸↑")).isTrue();
        assertThat(matches("education_code", "학력무관")).isTrue();
        assertThat(matches("education_code", null)).isTrue();
        assertThat(matches("education_code", "석사↑")).isFalse();

        jdbc.update("UPDATE user_profiles SET education_level = NULL WHERE user_id = ?", userId);
        assertThat(matches("education_code", "석사↑")).isTrue();   // 학력을 안 적었으면 거르지 않는다
    }

    @Test
    void 고용_형태는_고른_회원만_거른다() {
        assertThat(matches("job_type_codes", new String[]{"계약직"})).isTrue();

        jdbc.update("UPDATE user_profiles SET employment_types = '{정규직}' WHERE user_id = ?", userId);
        assertThat(matches("job_type_codes", new String[]{"계약직"})).isFalse();
        assertThat(matches("job_type_codes", new String[]{"정규직", "계약직"})).isTrue();
        assertThat(matches("job_type_codes", new String[]{})).isTrue();
    }

    // ───────── 도우미 ─────────

    private double scoreOf(Long positionId) {
        return scoringService.scoreAll(userId).scores().stream()
                .filter(s -> s.positionId() == positionId).findFirst().orElseThrow().score().doubleValue();
    }

    /** 공고의 한 칸만 바꿨을 때 조건을 통과하는지 */
    private boolean matches(String column, Object value) {
        return isScored(insertPosition(insertPosting(column, value), 0.55));
    }

    private boolean matchesYears(Integer min, Integer max) {
        Long posting = insertPosting("min_years", min);
        jdbc.update("UPDATE job_postings SET max_years = ? WHERE id = ?", max, posting);
        return isScored(insertPosition(posting, 0.55));
    }

    private boolean isScored(Long positionId) {
        return !scoringService.scorePositions(userId, List.of(positionId)).scores().isEmpty();
    }

    private Long insertPosting() {
        return insertPosting("status", "open");
    }

    /** 기본 회원의 조건을 모두 통과하는 공고에서 한 칸만 바꾼 공고 */
    private Long insertPosting(String column, Object value) {
        Long id = jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title, min_years, location_codes, job_codes,
                                          education_code, job_type_codes)
                VALUES (?, ?, 'https://example.com/test', '가짜 공고', 0, ARRAY[?, ?], ARRAY[?], '학력무관', '{정규직}')
                RETURNING id
                """, Long.class, companyId, "TEST-4-03-" + postingCount++, SEOUL, GANGNAM, ROLE);
        jdbc.update("UPDATE job_postings SET " + column + " = ? WHERE id = ?", value, id);
        return id;
    }

    private Long insertPosition(Long postingId, Double similarity) {
        return jdbc.queryForObject("""
                INSERT INTO positions (job_posting_id, name, embedding) VALUES (?, '가짜 부문', CAST(? AS vector))
                RETURNING id
                """, Long.class, postingId, similarity == null ? null : vector(similarity));
    }

    private Long insertRequirement(Long positionId, String type, Double similarity) {
        return jdbc.queryForObject("""
                INSERT INTO requirements (position_id, type, content, embedding) VALUES (?, ?, ?, CAST(? AS vector))
                RETURNING id
                """, Long.class, positionId, type, "가짜 요건 " + similarity, similarity == null ? null : vector(similarity));
    }

    private Long insertPrimaryResume(boolean withItem) {
        Long id = jdbc.queryForObject("""
                INSERT INTO resumes (user_id, title, embedding) VALUES (?, '가짜 이력서', CAST(? AS vector)) RETURNING id
                """, Long.class, userId, withItem ? vector(1.0) : null);
        if (withItem) {
            insertItem(id, vector(1.0));
        }
        jdbc.update("UPDATE users SET primary_resume_id = ? WHERE id = ?", id, userId);
        return id;
    }

    private void insertItem(Long resumeId, String vector) {
        jdbc.update("INSERT INTO resume_items (resume_id, type, content, embedding) VALUES (?, 'skill', '가짜 줄', CAST(? AS vector))",
                resumeId, vector);
    }

    /** 첫 번째 축 (1, 0, 0, ...) 과의 유사도가 similarity 인 길이 1 좌표 */
    private static float[] floats(double similarity) {
        float[] v = new float[AiEmbeddingClient.DIMENSION];
        v[0] = (float) similarity;
        v[1] = (float) Math.sqrt(1 - similarity * similarity);
        return v;
    }

    private static String vector(double similarity) {
        float[] v = floats(similarity);
        return IntStream.range(0, v.length).mapToObj(i -> String.format(Locale.ROOT, "%.8f", v[i]))
                .toList().toString();
    }
}
