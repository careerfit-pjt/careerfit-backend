package com.careerfit.posting.service;

import com.careerfit.posting.dto.CompanyData;
import com.careerfit.posting.entity.Company;
import com.careerfit.posting.repository.CompanyRepository;
import org.springframework.transaction.annotation.Transactional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class CompanyServiceTest {

    @Autowired
    CompanyService companyService;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    JsonMapper jsonMapper;

    @Test
    void 두번_수집했을_때_기존_회사_수정_신규_회사만_추가() throws Exception {
        long before = companyRepository.count();

        companyService.saveAll(read("sample/run-1/companies.json"));
        companyService.saveAll(read("sample/run-2/companies.json"));

        assertThat(companyRepository.count()).isEqualTo(before + 5);

        Company bada = companyRepository.findBySaraminCompanyId("SAMPLE-C004").orElseThrow();
        assertThat(bada.getIndustry()).isEqualTo("AI·소프트웨어");
    }

    private List<CompanyData> read(String path) throws Exception {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return jsonMapper.readValue(in, new TypeReference<List<CompanyData>>() {
            });
        }
    }

    @Test
    void 처음_보는_기업_새로_저장() throws Exception {
        long before = companyRepository.count();

        companyService.saveAll(read("sample/run-1/companies.json"));

        assertThat(companyRepository.count()).isEqualTo(before + 5);
        Company sample = companyRepository.findBySaraminCompanyId("SAMPLE-C001").orElseThrow();
        assertThat(sample.getName()).isEqualTo("(주)샘플테크");
        assertThat(sample.getIndustry()).isEqualTo("IT서비스");
    }

    @Test
    void 같은_기업_두번_들어와도_한줄 () throws Exception {
        long before = companyRepository.count();

        companyService.saveAll(read("sample/run-1/companies.json"));
        companyService.saveAll(read("sample/run-1/companies.json"));

        assertThat(companyRepository.count()).isEqualTo(before + 5);
    }

    @Test
    void 업종_없이_다시_들어오면_기존_업종_유지() throws Exception {
        companyService.saveAll(List.of(new CompanyData("TEST-1", "테스트회사", "IT")));
        companyService.saveAll(List.of(new CompanyData("TEST-1", "테스트회사", null)));

        Company company = companyRepository.findBySaraminCompanyId("TEST-1").orElseThrow();
        assertThat(company.getIndustry()).isEqualTo("IT");
    }

    @Test
    void 이름_없이_다시_들어오면_기존_이름_유지() {
        companyService.saveAll(List.of(new CompanyData("TEST-1", "테스트회사", null)));
        companyService.saveAll(List.of(new CompanyData("TEST-1", null, "IT")));

        Company company = companyRepository.findBySaraminCompanyId("TEST-1").orElseThrow();
        assertThat(company.getName()).isEqualTo("테스트회사");
        assertThat(company.getIndustry()).isEqualTo("IT");
    }

}
