package com.careerfit.posting.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import com.careerfit.posting.dto.CompanyData;
import com.careerfit.posting.dto.JobPostingData;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.JobPostingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 DB 로 마감 처리 확인 (2-03). 지금 시각을 2026-12-21 00:00 (서울)로 고정 */
@SpringBootTest
@Transactional
class JobPostingStatusServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-20T15:00:00Z");

    @Autowired
    JobPostingStatusService statusService;

    @Autowired
    JobPostingSaveService saveService;

    @Autowired
    CompanyService companyService;

    @Autowired
    PostingImportService importService;

    @Autowired
    JobPostingRepository postings;

    @TestBean
    Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @BeforeEach
    void setUp() {
        companyService.saveAll(List.of(new CompanyData("TEST-C1", "한빛은행", null)));
    }

    @Test
    void 마감_시각이_지나면_닫고_지우지는_않는다() {
        save("마감일", NOW.minusSeconds(1));

        statusService.refresh();

        assertThat(status()).isEqualTo("closed");
        assertThat(find().getTitle()).isEqualTo("테스트 공고");
    }

    @Test
    void 마감_시각까지는_열려_있다() {
        save("마감일", NOW);

        statusService.refresh();

        assertThat(status()).isEqualTo("open");
    }

    @Test
    void 두_번_돌려도_결과가_같다() {
        save("마감일", NOW.minusSeconds(1));

        statusService.refresh();
        statusService.refresh();

        assertThat(status()).isEqualTo("closed");
    }

    @Test
    void 마감이_연장되면_다시_연다() {
        save("마감일", NOW.minusSeconds(1));
        statusService.refresh();

        save("마감일", NOW.plusSeconds(3600));
        statusService.refresh();

        assertThat(status()).isEqualTo("open");
    }

    @Test
    void 닫힌_공고가_채용시로_바뀌면_다시_연다() {
        save("마감일", NOW.minusSeconds(1));
        statusService.refresh();

        save("채용시", NOW.minusSeconds(1));   // 옛 마감일이 남아 와도 비운다
        statusService.refresh();

        assertThat(find().getDeadline()).isNull();
        assertThat(status()).isEqualTo("open");
    }

    @Test
    void 다시_수집해도_마감일이_지났으면_닫힌_채로_둔다() {
        save("마감일", NOW.minusSeconds(1));
        statusService.refresh();

        save("마감일", NOW.minusSeconds(1));

        assertThat(status()).isEqualTo("closed");
    }

    @ParameterizedTest
    @ValueSource(strings = {"채용시", "상시채용", "수시", "2", "3", "4"})
    void 정해진_마감일이_없는_방식이면_마감일을_비우고_닫지_않는다(String closeType) {
        save(closeType, NOW.minusSeconds(1));   // 마감일이 잘못 들어와도

        statusService.refresh();

        assertThat(find().getDeadline()).isNull();
        assertThat(status()).isEqualTo("open");
    }

    @ParameterizedTest
    @ValueSource(strings = {"마감일", "접수 마감일", "1"})
    void 마감일_방식이면_마감일을_저장한다(String closeType) {
        save(closeType, NOW.plusSeconds(3600));

        assertThat(find().getDeadline()).isEqualTo(NOW.plusSeconds(3600));
    }

    @Test
    void 데이터를_가져오면_새_공고가_추가되고_마감_공고는_닫힌다() throws IOException {
        importService.importFrom(sample("run-1"));
        assertThat(status("SAMPLE-1006")).isEqualTo("closed");   // 마감 12/10
        assertThat(status("SAMPLE-1001")).isEqualTo("open");
        assertThat(status("SAMPLE-1003")).isEqualTo("open");     // 채용시
        assertThat(postings.findByExternalId("SAMPLE-1009")).isEmpty();

        importService.importFrom(sample("run-2"));
        assertThat(status("SAMPLE-1009")).isEqualTo("open");     // 새 공고
        assertThat(status("SAMPLE-1006")).isEqualTo("closed");
    }

    // 보조 함수

    /** 저장하고 DB 에 반영. 수정 시각이 없어서 다시 부르면 항상 고쳐진다 */
    private void save(String closeType, Instant deadline) {
        saveService.saveAll(List.of(new JobPostingData("TEST-C1", "TEST-STATUS", "https://example.com/TEST-STATUS",
                "테스트 공고", null, null, null, null, null, null, null, null, null, null,
                null, deadline, closeType, null, null)));
        postings.flush();
    }

    private JobPosting find() {
        return postings.findByExternalId("TEST-STATUS").orElseThrow();
    }

    private String status() {
        return find().getStatus();
    }

    private String status(String externalId) {
        return postings.findByExternalId(externalId).orElseThrow().getStatus();
    }

    private static Path sample(String run) throws IOException {
        return new ClassPathResource("sample/" + run).getFile().toPath();
    }
}
