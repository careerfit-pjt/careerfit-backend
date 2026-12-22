package com.careerfit.posting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 오래된 마감 공고 정리 (S-04). 진짜 DB.
 * 시계를 2001년으로 돌려 두어서, 로컬 DB 의 진짜 공고(2026년 마감)는 기준보다 새것이라 지워지지 않는다.
 * 지우는 트랜잭션을 실제로 커밋해야 해서 @Transactional 없이 돌리고, 만든 데이터는 끝나면 지운다.
 */
@SpringBootTest
class PostingCleanupServiceTest {

    private static final Instant NOW = Instant.parse("2001-06-01T00:00:00Z");

    @TestBean
    Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @Autowired
    PostingCleanupService cleanupService;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    String tag;
    Long me;
    Long companyId;

    @BeforeEach
    void setUp() {
        tag = "CLEANUP-TEST-" + System.nanoTime();
        me = insert("INSERT INTO users (email, name, password_hash) VALUES (?, '테스트', 'x') RETURNING id",
                tag + "@test.local");
        companyId = insert("INSERT INTO companies (saramin_company_id, name) VALUES (?, '가나소프트') RETURNING id", tag);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM users WHERE id = ?", me);   // 지원 · 스크랩 · 자소서 · 분석은 같이 지워짐
        jdbc.update("DELETE FROM job_postings WHERE company_id = ?", companyId);
        jdbc.update("DELETE FROM companies WHERE id = ?", companyId);
    }

    @Test
    void 오래된_마감_공고는_부문_요건_추천과_같이_지우고_기업은_남긴다() {
        Long old = posting("closed", daysAgo(91));
        Long position = position(old);
        insert("INSERT INTO requirements (position_id, type, content) VALUES (?, 'required', 'Java') RETURNING id", position);
        jdbc.update("INSERT INTO recommendations (user_id, position_id, score, reason) VALUES (?, ?, 80, 'new_posting')",
                me, position);

        assertThat(cleanupService.run()).isEqualTo(1);

        assertThat(exists("job_postings", old)).isFalse();
        assertThat(count("SELECT COUNT(*) FROM positions WHERE id = ?", position)).isZero();
        assertThat(count("SELECT COUNT(*) FROM requirements WHERE position_id = ?", position)).isZero();
        assertThat(count("SELECT COUNT(*) FROM recommendations WHERE position_id = ?", position)).isZero();
        assertThat(exists("companies", companyId)).isTrue();
    }

    @Test
    void 열린_공고_최근_마감_마감일_없음은_남긴다() {
        Long open = posting("open", daysAgo(200));
        Long recent = posting("closed", daysAgo(89));
        Long noDeadline = posting("closed", null);
        Long old = posting("closed", daysAgo(91));

        assertThat(cleanupService.run()).isEqualTo(1);

        assertThat(exists("job_postings", open)).isTrue();
        assertThat(exists("job_postings", recent)).isTrue();
        assertThat(exists("job_postings", noDeadline)).isTrue();
        assertThat(exists("job_postings", old)).isFalse();
    }

    @Test
    void 지원_스크랩_자소서_분석이_걸린_공고는_남기고_회원_데이터도_그대로() {
        Long applied = posting("closed", daysAgo(200));
        jdbc.update("INSERT INTO applications (user_id, job_posting_id) VALUES (?, ?)", me, applied);
        Long scrapped = posting("closed", daysAgo(200));
        jdbc.update("INSERT INTO scraps (user_id, job_posting_id) VALUES (?, ?)", me, scrapped);
        Long letter = posting("closed", daysAgo(200));
        jdbc.update("INSERT INTO cover_letters (user_id, job_posting_id, title, content) VALUES (?, ?, '자소서', '내용')",
                me, letter);
        // 공고 연결은 없고 첨삭 기준 부문만 이 공고 것인 자소서
        Long letterPosition = posting("closed", daysAgo(200));
        jdbc.update("INSERT INTO cover_letters (user_id, position_id, title, content) VALUES (?, ?, '공통', '내용')",
                me, position(letterPosition));
        Long analyzed = posting("closed", daysAgo(200));
        Long resume = insert("INSERT INTO resumes (user_id, title) VALUES (?, '이력서') RETURNING id", me);
        jdbc.update("INSERT INTO analyses (user_id, position_id, resume_id, score) VALUES (?, ?, ?, 50)",
                me, position(analyzed), resume);

        assertThat(cleanupService.run()).isZero();

        for (Long id : List.of(applied, scrapped, letter, letterPosition, analyzed)) {
            assertThat(exists("job_postings", id)).as("공고 %d", id).isTrue();
        }
        assertThat(count("SELECT COUNT(*) FROM scraps WHERE user_id = ?", me)).isOne();
        assertThat(count("SELECT COUNT(*) FROM cover_letters WHERE user_id = ? AND job_posting_id = ?", me, letter)).isOne();
        assertThat(count("SELECT COUNT(*) FROM cover_letters WHERE user_id = ? AND position_id IS NOT NULL", me)).isOne();
    }

    @Test
    void 한_번에_지우는_수보다_많아도_다_지운다() {
        int n = PostingCleanupService.BATCH + 5;
        for (int i = 0; i < n; i++) {
            posting("closed", daysAgo(100));
        }

        assertThat(cleanupService.run()).isEqualTo(n);
        assertThat(count("SELECT COUNT(*) FROM job_postings WHERE company_id = ?", companyId)).isZero();
    }

    @Test
    void 지우는_순간_누가_스크랩하는_중이면_그_공고는_남기고_스크랩도_남는다() throws Exception {
        Long busy = posting("closed", daysAgo(200));
        Long free = posting("closed", daysAgo(200));
        CountDownLatch scrapInserted = new CountDownLatch(1);
        CountDownLatch cleanupDone = new CountDownLatch(1);

        // 스크랩을 넣고 (공고 줄이 잠김) 정리가 끝날 때까지 커밋하지 않는다
        CompletableFuture<Void> scrap = CompletableFuture.runAsync(() -> tx.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO scraps (user_id, job_posting_id) VALUES (?, ?)", me, busy);
            scrapInserted.countDown();
            await(cleanupDone);
        }));
        await(scrapInserted);

        int deleted = cleanupService.run();
        cleanupDone.countDown();
        scrap.get(10, TimeUnit.SECONDS);

        assertThat(deleted).isEqualTo(1);
        assertThat(exists("job_postings", free)).isFalse();
        assertThat(exists("job_postings", busy)).isTrue();
        assertThat(count("SELECT COUNT(*) FROM scraps WHERE user_id = ? AND job_posting_id = ?", me, busy)).isOne();
    }

    @Test
    void 남기는_일수가_1보다_작으면_서버가_안_뜬다() {
        assertThatThrownBy(() -> new PostingCleanupService(null, null, clock, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("keep-days");
    }

    // 보조 함수

    private static Instant daysAgo(int days) {
        return NOW.minus(Duration.ofDays(days));
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private Long posting(String status, Instant deadline) {
        return insert("INSERT INTO job_postings (company_id, external_id, url, title, status, deadline) "
                        + "VALUES (?, ?, 'https://example.test', '테스트 공고', ?, ?) RETURNING id",
                companyId, tag + "-" + System.nanoTime(), status, deadline == null ? null : Timestamp.from(deadline));
    }

    private Long position(Long postingId) {
        return insert("INSERT INTO positions (job_posting_id, name) VALUES (?, ?) RETURNING id",
                postingId, "부문 " + System.nanoTime());
    }

    private boolean exists(String table, Long id) {
        return count("SELECT COUNT(*) FROM " + table + " WHERE id = ?", id) == 1;
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private Long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
