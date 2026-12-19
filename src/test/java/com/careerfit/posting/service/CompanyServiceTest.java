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
}
