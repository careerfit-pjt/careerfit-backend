package com.careerfit.activity.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.posting.entity.Company;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.CompanyRepository;
import com.careerfit.posting.repository.JobPostingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 같은 공고 담기가 동시에 여러 번 와도 모두 성공하고 줄은 1개 (5-07 완료 조건: 복합 PK + ON CONFLICT DO NOTHING).
 * 트랜잭션을 실제로 커밋해야 해서 @Transactional 없이 돌리고, 끝나면 만든 회원 · 공고 · 기업을 지운다.
 */
@SpringBootTest
class ScrapServiceConcurrencyTest {

    private static final int REQUESTS = 8;

    @Autowired
    ScrapService scrapService;

    @Autowired
    UserRepository users;

    @Autowired
    CompanyRepository companies;

    @Autowired
    JobPostingRepository jobPostings;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long postingId;
    private Long companyId;

    @AfterEach
    void tearDown() {
        // scraps 는 회원 · 공고 둘 다 ON DELETE CASCADE
        if (postingId != null) {
            jobPostings.deleteById(postingId);
        }
        if (companyId != null) {
            companies.deleteById(companyId);
        }
        if (userId != null) {
            users.deleteById(userId);
        }
    }

    @Test
    void 같은_공고를_동시에_담아도_모두_성공하고_줄은_하나() throws Exception {
        userId = users.saveAndFlush(new User("scrap-race@test.careerfit", "심민아", "hash")).getId();
        Company company = companies.saveAndFlush(Company.builder()
                .saraminCompanyId("TEST-SCRAP-RACE-COMPANY")
                .name("(주)동시성테스트")
                .build());
        companyId = company.getId();
        postingId = jobPostings.saveAndFlush(JobPosting.builder()
                .company(company)
                .externalId("TEST-SCRAP-RACE-1")
                .url("https://example.com/TEST-SCRAP-RACE-1")
                .title("동시 담기 테스트 공고")
                .build()).getId();

        CountDownLatch start = new CountDownLatch(1);
        Callable<Void> add = () -> {
            start.await();
            scrapService.add(userId, postingId);
            return null;
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(REQUESTS)) {
            List<Future<Void>> results = new ArrayList<>();
            for (int i = 0; i < REQUESTS; i++) {
                results.add(pool.submit(add));
            }
            start.countDown();
            for (Future<Void> result : results) {
                result.get();   // 하나라도 예외가 나면 여기서 실패
            }
        }

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM scraps WHERE user_id = ? AND job_posting_id = ?", Long.class, userId, postingId))
                .isEqualTo(1L);
    }
}
