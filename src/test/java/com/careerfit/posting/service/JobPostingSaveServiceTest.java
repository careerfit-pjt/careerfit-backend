package com.careerfit.posting.service;

import com.careerfit.posting.dto.CompanyData;
import com.careerfit.posting.dto.JobPostingBodyData;
import com.careerfit.posting.dto.JobPostingData;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.JobPostingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class JobPostingSaveServiceTest {

    @Autowired
    JobPostingSaveService jobPostingSaveService;

    @Autowired
    CompanyService companyService;

    @Autowired
    JobPostingRepository jobPostingRepository;

    @Autowired
    JsonMapper jsonMapper;

    @Test
    void 두번_수집하면_공고_9줄() throws Exception{
        long before = jobPostingRepository.count();

        collect("run-1");
        collect("run-2");

        assertThat(jobPostingRepository.count()).isEqualTo(before + 9);
    }

    @Test
    void 같은_공고_두번_수집해도_한줄() throws Exception {
        long before = jobPostingRepository.count();

        collect("run-1");
        collect("run-1");

        assertThat(jobPostingRepository.count()).isEqualTo(before + 8);
    }

    @Test
    void modifiedAt이_바뀐_공고는_내용_바뀜() throws Exception {
        collect("run-1");
        collect("run-2");

        JobPosting posting = jobPostingRepository.findByExternalId("SAMPLE-1001").orElseThrow();
        assertThat(posting.getTitle()).endsWith("마감 연장");
    }

    @Test
    void 회사가_없는_공고는_건너뜀()  {
        long before = jobPostingRepository.count();

        jobPostingSaveService.saveAll(List.of(posting("TEST-1", "존재하지 않는 회사", null,
        Instant.parse("2026-12-10T00:00:00Z"))));

        assertThat(jobPostingRepository.count()).isEqualTo(before);
    }

    // 공고자체는 안바껴도 본문은 바뀌었을때 어케 되는지 확인해야 됨
    @Test
    void 본문이_나중에_들어오면_저장되고_분석대기로() {
        companyService.saveAll(List.of(new CompanyData("TEST-C1", "테스트회사", null)));
        Instant sameTime = Instant.parse("2026-12-10T00:00:00Z");

        jobPostingSaveService.saveAll(List.of(posting("TEST-P1", "TEST-C1", null, sameTime)));
        jobPostingSaveService.saveAll(List.of(posting("TEST-P1", "TEST-C1", "주요업무\n- API 개발", sameTime)));

        JobPosting posting = jobPostingRepository.findByExternalId("TEST-P1").orElseThrow();
        assertThat(posting.getRawContent()).isEqualTo("주요업무\n- API 개발");
        assertThat(posting.getParseStatus()).isEqualTo("pending");
    }

    /** 실제 수집 순서대로 회사 먼저 저장하고 공고 나중에 */
    private void collect(String run) throws Exception {
        companyService.saveAll(read("sample/" + run + "/companies.json", new TypeReference<>() {
        }));
        jobPostingSaveService.saveAll(read("sample/" + run + "/postings.json", new TypeReference<>() {
        }));
    }

    private <T> List<T> read(String path, TypeReference<List<T>> type) throws Exception {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return jsonMapper.readValue(in, type);
        }
    }

    @Test
    void 수정시각이_없으면_다시_수집할때_항상_고침() {
        companyService.saveAll(List.of(new CompanyData("TEST-C1", "테스트회사", null)));

        jobPostingSaveService.saveAll(List.of(postingWithTitle("TEST-P1", "처음 제목")));
        jobPostingSaveService.saveAll(List.of(postingWithTitle("TEST-P1", "바뀐 제목")));

        JobPosting posting = jobPostingRepository.findByExternalId("TEST-P1").orElseThrow();
        assertThat(posting.getTitle()).isEqualTo("바뀐 제목");
    }

    @Test
    void 본문만_따로_저장해도_다른_칸은_그대로() {
        companyService.saveAll(List.of(new CompanyData("TEST-C1", "테스트회사", null)));
        jobPostingSaveService.saveAll(List.of(posting("TEST-P1", "TEST-C1", null, Instant.parse("2026-12-10T00:00:00Z"))));

        jobPostingSaveService.saveBodies(List.of(new JobPostingBodyData("TEST-P1", "주요업무\n- API 개발")));

        JobPosting posting = jobPostingRepository.findByExternalId("TEST-P1").orElseThrow();
        assertThat(posting.getRawContent()).isEqualTo("주요업무\n- API 개발");
        assertThat(posting.getUrl()).isEqualTo("https://example.com/TEST-P1");
        assertThat(posting.getTitle()).isEqualTo("테스트 공고");
    }

    @Test
    void 빈_본문이_들어오면_기존_본문_유지() {
        companyService.saveAll(List.of(new CompanyData("TEST-C1", "테스트회사", null)));
        jobPostingSaveService.saveAll(List.of(posting("TEST-P1", "TEST-C1", "원래 본문", Instant.parse("2026-12-10T00:00:00Z"))));

        jobPostingSaveService.saveBodies(List.of(new JobPostingBodyData("TEST-P1", "")));

        JobPosting posting = jobPostingRepository.findByExternalId("TEST-P1").orElseThrow();
        assertThat(posting.getRawContent()).isEqualTo("원래 본문");
    }

    private JobPostingData posting(String externalId, String companyId, String rawContent, Instant modifiedAt) {
        return new JobPostingData(companyId, externalId, "https://example.com/" + externalId, "테스트 공고",
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, rawContent, modifiedAt);
    }

    /** 수정 시각 없이 제목만 바꾸는 공고 */
    private JobPostingData postingWithTitle(String externalId, String title) {
        return new JobPostingData("TEST-C1", externalId, "https://example.com/" + externalId, title,
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }
}

