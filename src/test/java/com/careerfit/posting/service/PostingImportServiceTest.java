package com.careerfit.posting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.careerfit.posting.entity.Company;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.CompanyRepository;
import com.careerfit.posting.repository.JobPostingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 파일 + 진짜 DB 로 가져오기 확인 (2-01). 끝나면 @Transactional 이 되돌린다 */
@SpringBootTest
@Transactional
class PostingImportServiceTest {

    @Autowired
    PostingImportService importService;

    @Autowired
    CompanyRepository companies;

    @Autowired
    JobPostingRepository postings;

    @TempDir
    Path tempDir;

    @Test
    void 파일에서_기업과_공고를_뽑아_연결해서_저장한다() throws IOException {
        importService.importFrom(sample("run-1"));

        Company company = companies.findBySaraminCompanyId("SAMPLE-C001").orElseThrow();
        assertThat(company.getName()).isEqualTo("(주)샘플테크");
        assertThat(company.getIndustry()).isEqualTo("IT서비스");

        JobPosting posting = posting("SAMPLE-1001");
        assertThat(posting.getCompany().getId()).isEqualTo(company.getId());
        assertThat(posting.getTitle()).isEqualTo("[샘플테크] 백엔드 개발자 (Java/Spring)");
        assertThat(posting.getJobCodes()).containsExactly("84", "235", "291");
        assertThat(posting.getDeadline()).isEqualTo("2027-01-15T14:59:59Z");
        assertThat(posting.getRawContent()).startsWith("주요업무");
    }

    @Test
    void 같은_파일을_두_번_가져와도_늘지_않는다() throws IOException {
        importService.importFrom(sample("run-1"));
        long companyCount = companies.count();
        long postingCount = postings.count();

        importService.importFrom(sample("run-1"));

        assertThat(companies.count()).isEqualTo(companyCount);
        assertThat(postings.count()).isEqualTo(postingCount);
    }

    @Test
    void 다음_데이터를_가져오면_바뀐_기업과_공고가_고쳐진다() throws IOException {
        importService.importFrom(sample("run-1"));

        importService.importFrom(sample("run-2"));

        assertThat(companies.findBySaraminCompanyId("SAMPLE-C004").orElseThrow().getIndustry())
                .isEqualTo("AI·소프트웨어");   // run-1 에서는 비어 있었음
        assertThat(posting("SAMPLE-1001").getDeadline()).isEqualTo("2027-01-31T14:59:59Z");   // 마감 연장
    }

    @Test
    void 파일이_없으면_어느_파일인지_알려_준다() {
        assertThatThrownBy(() -> importService.importFrom(tempDir))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("companies.json");
    }

    @Test
    void 공고_파일이_깨졌으면_기업도_저장하지_않는다() throws IOException {
        Files.writeString(tempDir.resolve("companies.json"),
                "[{\"saramin_company_id\":\"TEST-IMPORT\",\"name\":\"한빛은행\",\"industry\":null}]");
        Files.writeString(tempDir.resolve("postings.json"), "[{\"external_id\":");

        assertThatThrownBy(() -> importService.importFrom(tempDir)).isInstanceOf(RuntimeException.class);

        assertThat(companies.findBySaraminCompanyId("TEST-IMPORT")).isEmpty();
    }

    private JobPosting posting(String externalId) {
        return postings.findByExternalId(externalId).orElseThrow();
    }

    private static Path sample(String run) throws IOException {
        return new ClassPathResource("sample/" + run).getFile().toPath();
    }
}
