package com.careerfit.activity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.careerfit.activity.dto.ApplicationCreateRequest;
import com.careerfit.activity.entity.Application;
import com.careerfit.activity.repository.ApplicationRepository;
import com.careerfit.coverletter.dto.CoverLetterCreateRequest;
import com.careerfit.coverletter.service.CoverLetterService;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.global.error.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 지원 기록 · 자소서에 요청이 동시에 올 때 (5-03 재검토에서 찾은 것).
 * 트랜잭션을 실제로 커밋해야 해서 @Transactional 없이 돌리고, 끝나면 만든 회원 · 공고 · 기업을 지운다.
 */
@SpringBootTest
class ApplicationConcurrencyTest {

    private static final int REQUESTS = 8;
    private static final int ROUNDS = 10;

    @Autowired
    ApplicationService applicationService;

    @Autowired
    CoverLetterService coverLetterService;

    @Autowired
    ApplicationRepository applications;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcTemplate jdbc;

    Long userId;
    Long companyId;
    Long postingId;

    @BeforeEach
    void setUp() {
        userId = insert("INSERT INTO users (email, name, password_hash) VALUES ('app-race@test.careerfit', '최효은', 'x') RETURNING id");
        companyId = insert("INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-APP-RACE', '한빛은행') RETURNING id");
        postingId = posting("TEST-APP-RACE-1");
    }

    @AfterEach
    void tearDown() {
        // 지원 · 자소서는 회원을 지우면 같이 지워지고 (CASCADE), 그다음에 공고 · 기업
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
        jdbc.update("DELETE FROM job_postings WHERE company_id = ?", companyId);
        jdbc.update("DELETE FROM companies WHERE id = ?", companyId);
    }

    @Test
    void 같은_공고를_동시에_추가하면_하나만_만들어지고_나머지는_409와_그_번호() throws Exception {
        List<Object> results = runAtOnce(REQUESTS,
                () -> applicationService.create(userId, new ApplicationCreateRequest(postingId, null, null)).id());

        List<Long> created = results.stream().filter(Long.class::isInstance).map(Long.class::cast).toList();
        assertThat(created).hasSize(1);
        assertThat(results).filteredOn(BusinessException.class::isInstance).hasSize(REQUESTS - 1)
                .allSatisfy(e -> {
                    BusinessException error = (BusinessException) e;
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.APPLICATION_EXISTS);
                    assertThat(error.getDetails()).isEqualTo(Map.of("existing_id", created.getFirst()));
                });
        assertThat(count("applications")).isEqualTo(1);
    }

    @Test
    void 지원_기록을_동시에_두_번_지우면_하나는_성공하고_하나는_404() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Long id = applicationService.create(userId, new ApplicationCreateRequest(postingId, null, null)).id();

            List<Object> results = runAtOnce(2, () -> {
                applicationService.delete(userId, id);
                return "deleted";
            });

            assertThat(results).containsOnlyOnce("deleted");
            assertThat(results).filteredOn(BusinessException.class::isInstance).singleElement()
                    .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        }
    }

    @Test
    void 자소서를_동시에_두_번_지우면_하나는_성공하고_하나는_404() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Long id = coverLetterService.create(userId, new CoverLetterCreateRequest(null, "공통 " + round, "내용")).id();

            List<Object> results = runAtOnce(2, () -> {
                coverLetterService.delete(userId, id);
                return "deleted";
            });

            assertThat(results).containsOnlyOnce("deleted");
            assertThat(results).filteredOn(BusinessException.class::isInstance).singleElement()
                    .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        }
    }

    @Test
    void 단계와_일정을_동시에_고쳐도_둘_다_남는다() throws Exception {
        Long id = applicationService.create(userId, new ApplicationCreateRequest(postingId, "document", null)).id();
        Instant event = Instant.parse("2026-12-24T05:00:00Z");
        CountDownLatch bothLoaded = new CountDownLatch(2);

        // 두 트랜잭션이 같은 줄을 먼저 다 읽은 뒤에 각자 다른 칸을 고쳐서 저장한다
        runAtOnce(2, List.<Callable<Object>>of(
                () -> tx.execute(status -> {
                    Application application = applications.findById(id).orElseThrow();
                    await(bothLoaded);
                    application.changeStage("interview", Instant.now());
                    return null;
                }),
                () -> tx.execute(status -> {
                    Application application = applications.findById(id).orElseThrow();
                    await(bothLoaded);
                    application.changeNextEventAt(event);
                    return null;
                })));

        Map<String, Object> row = jdbc.queryForMap("SELECT stage, next_event_at FROM applications WHERE id = ?", id);
        assertThat(row.get("stage")).isEqualTo("interview");
        assertThat(((java.sql.Timestamp) row.get("next_event_at")).toInstant()).isEqualTo(event);
    }

    @Test
    void 고치는_중에_다른_요청이_지우면_404() {
        Long id = applicationService.create(userId, new ApplicationCreateRequest(postingId, "document", null)).id();

        assertThatThrownBy(() -> tx.execute(status -> {
            Application application = applications.findById(id).orElseThrow();
            jdbc.update("DELETE FROM applications WHERE id = ?", id);   // 다른 요청이 먼저 지우고 커밋한 셈
            application.changeStage("interview", Instant.now());
            return null;
        })).isInstanceOfSatisfying(ObjectOptimisticLockingFailureException.class, e ->
                assertThat(new GlobalExceptionHandler().handleRowGone(e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    // 보조 함수

    /** 같은 일을 n 개 동시에 시작한다. 결과는 돌려준 값 또는 던진 예외 */
    private static List<Object> runAtOnce(int n, Callable<Object> task) throws Exception {
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            tasks.add(task);
        }
        return runAtOnce(n, tasks);
    }

    private static List<Object> runAtOnce(int n, List<Callable<Object>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Object> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(n)) {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            for (Future<Object> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    results.add(e.getCause());
                }
            }
        }
        return results;
    }

    private static void await(CountDownLatch latch) {
        latch.countDown();
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?", Long.class, userId);
    }

    private Long posting(String externalId) {
        return insert("INSERT INTO job_postings (company_id, external_id, url, title) VALUES (?, ?, 'https://example.com', '동시성 테스트 공고') RETURNING id",
                companyId, externalId);
    }

    private Long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
