package com.careerfit.posting.service;

import com.careerfit.posting.dto.CompanyData;
import com.careerfit.posting.entity.Company;
import com.careerfit.posting.repository.CompanyRepository;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CompanyService {

    private final CompanyRepository companyRepository;

    @Transactional
    public void saveAll(List<CompanyData> companies) {
        for (CompanyData data : companies) {
            upsert(data);
        }
    }

    private void upsert(CompanyData data) {
        companyRepository.findBySaraminCompanyId(data.saraminCompanyId())
                .ifPresentOrElse(
                        company -> company.updateInfo(data.name(), data.industry()),
                        () -> companyRepository.save(Company.builder()
                                .saraminCompanyId(data.saraminCompanyId())
                                .name(data.name())
                                .industry(data.industry())
                                .build())
                );
    }
}
