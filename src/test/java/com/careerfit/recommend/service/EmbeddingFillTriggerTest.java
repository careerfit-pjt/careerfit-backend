package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.service.ProfileService;
import com.careerfit.posting.dto.CompanyData;
import com.careerfit.posting.dto.JobPostingData;
import com.careerfit.posting.dto.ParseMode;
import com.careerfit.posting.repository.PostingParseRepository;
import com.careerfit.posting.service.CompanyService;
import com.careerfit.posting.service.JobPostingSaveService;
import com.careerfit.posting.service.PostingParseService;
import com.careerfit.recommend.dto.EmbeddingNeededEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.resume.dto.ResumeItemInput;
import com.careerfit.resume.dto.ResumeRevisionRequest;
import com.careerfit.resume.service.ResumeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 저장이 커밋되면 좌표 채우기가 불리는지 (4-02).
 * 커밋이 필요해서 @Transactional 없이 돌리고 끝나면 지운다. 채우기 자체는 가짜라 다른 줄은 건드리지 않는다.
 */
@SpringBootTest
class EmbeddingFillTriggerTest {

    static final int WAIT = 3_000;
    static final String VECTOR = "[" + String.join(",", Collections.nCopies(1024, "0.5")) + "]";

    @Autowired
    EmbeddingFillTrigger trigger;
    @Autowired
    ProfileService profileService;
    @Autowired
    ResumeService resumeService;
    @Autowired
    CompanyService companyService;
    @Autowired
    JobPostingSaveService postingSaveService;
    @Autowired
    PostingParseService parseService;
    @Autowired
    ApplicationEventPublisher events;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    EmbeddingFillService fillService;
    @MockitoBean
    PostingParseRepository parseRepository;

    Long userId;

    @BeforeEach
    void setUp() {
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, name, password_hash) VALUES ('embed-trigger@test.careerfit', '가짜회원', 'x')
                RETURNING id
                """, Long.class);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
        jdbc.update("DELETE FROM job_postings WHERE external_id LIKE 'EMB-TEST-%'");
        jdbc.update("DELETE FROM companies WHERE saramin_company_id LIKE 'EMB-TEST-%'");
    }

    @Test
    void 폼을_다시_저장하면_예전_좌표를_비우고_채우기를_부른다() {
        saveProfile();
        jdbc.update("UPDATE user_profiles SET profile_embedding = CAST(? AS vector) WHERE user_id = ?", VECTOR, userId);

        saveProfile();

        assertThat(jdbc.queryForObject("SELECT profile_embedding IS NULL FROM user_profiles WHERE user_id = ?",
                Boolean.class, userId)).isTrue();
        verify(fillService, timeout(WAIT).atLeastOnce()).fill(EmbeddingScope.PROFILE);
    }

    @Test
    void 이력서를_수정하면_새_버전을_채우라고_부른다() {
        Long resumeId = jdbc.queryForObject("INSERT INTO resumes (user_id, title) VALUES (?, '가짜 이력서') RETURNING id",
                Long.class, userId);

        resumeService.revise(userId, resumeId,
                new ResumeRevisionRequest(null, List.of(new ResumeItemInput("skill", "Java"))));

        verify(fillService, timeout(WAIT)).fill(EmbeddingScope.RESUME);
    }

    @Test
    void 공고_정리가_끝나면_부른다() {
        parseService.parse(ParseMode.PENDING);

        verify(fillService, timeout(WAIT)).fill(EmbeddingScope.POSTING);
    }

    @Test
    void 공고_제목이나_키워드가_바뀌면_부문_좌표를_비우고_그대로면_둔다() {
        companyService.saveAll(List.of(new CompanyData("EMB-TEST-C", "가짜회사", null)));
        postingSaveService.saveAll(List.of(posting("가짜 제목", "Java")));
        Long positionId = jdbc.queryForObject("""
                INSERT INTO positions (job_posting_id, name, embedding)
                SELECT id, '백엔드', CAST(? AS vector) FROM job_postings WHERE external_id = 'EMB-TEST-1' RETURNING id
                """, Long.class, VECTOR);

        postingSaveService.saveAll(List.of(posting("가짜 제목", "Java")));
        assertThat(isPositionEmpty(positionId)).isFalse();
        verify(fillService, never()).fill(EmbeddingScope.POSTING);

        postingSaveService.saveAll(List.of(posting("가짜 제목", "Java, Spring")));
        assertThat(isPositionEmpty(positionId)).isTrue();
        verify(fillService, timeout(WAIT)).fill(EmbeddingScope.POSTING);
    }

    @Test
    void 롤백되면_부르지_않는다() {
        tx.executeWithoutResult(status -> {
            events.publishEvent(new EmbeddingNeededEvent(EmbeddingScope.RESUME));
            status.setRollbackOnly();
        });

        verify(fillService, after(300).never()).fill(EmbeddingScope.RESUME);
    }

    @Test
    void 채우는_중에_여러_번_불려도_한_번만_더_돈다() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        willAnswer(invocation -> {
            started.countDown();
            finish.await();
            return null;
        }).given(fillService).fill(EmbeddingScope.RESUME);

        requestResume();
        started.await();
        for (int i = 0; i < 5; i++) {
            requestResume();
        }
        finish.countDown();

        verify(fillService, after(500).times(2)).fill(EmbeddingScope.RESUME);
    }

    @Test
    void 한_번_실패해도_다음_요청은_받는다() {
        willThrow(new BusinessException(ErrorCode.AI_FAILED)).given(fillService).fill(EmbeddingScope.RESUME);

        requestResume();
        verify(fillService, timeout(WAIT)).fill(EmbeddingScope.RESUME);
        requestResume();
        verify(fillService, timeout(WAIT).times(2)).fill(EmbeddingScope.RESUME);
    }

    @Test
    void 정해진_시각에는_전부_부른다() {
        trigger.fillAll();

        for (EmbeddingScope scope : EmbeddingScope.values()) {
            verify(fillService, timeout(WAIT).atLeastOnce()).fill(scope);
        }
    }

    private static JobPostingData posting(String title, String keywords) {
        return new JobPostingData("EMB-TEST-C", "EMB-TEST-1", "https://example.com/test", title, null, null, null, null,
                List.of(), List.of(), List.of(), null, null, keywords, null, null, null, null, null);
    }

    private void requestResume() {
        events.publishEvent(new EmbeddingNeededEvent(EmbeddingScope.RESUME));
    }

    private void saveProfile() {
        profileService.save(userId, new ProfileRequest(List.of("84"), null, List.of("101000"), null, null, null, null,
                List.of("Java"), null));
    }

    private boolean isPositionEmpty(Long positionId) {
        return jdbc.queryForObject("SELECT embedding IS NULL FROM positions WHERE id = ?", Boolean.class, positionId);
    }
}
