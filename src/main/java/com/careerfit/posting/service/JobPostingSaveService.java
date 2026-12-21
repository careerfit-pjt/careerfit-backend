package com.careerfit.posting.service;

import com.careerfit.posting.dto.JobPostingBodyData;
import com.careerfit.posting.dto.JobPostingData;
import com.careerfit.posting.entity.Company;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.CompanyRepository;
import com.careerfit.posting.repository.JobPostingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobPostingSaveService {

    private final JobPostingRepository jobPostingRepository;
    private final CompanyRepository companyRepository;

    @Transactional
    public void saveAll(List<JobPostingData> postings) {
        for (JobPostingData data : postings) {
            upsert(data);
        }
    }

    /** id로 찾고 있으면 변경 업데이트, 없으면 새로 만들기 */
    private void upsert(JobPostingData data) {
        jobPostingRepository.findByExternalId(data.externalId())
                .ifPresentOrElse(
                        posting -> updateIfChanged(posting, data),
                        () -> create(data)
                );
    }

    @Transactional
    public void saveBodies(List<JobPostingBodyData> bodies) {
        for (JobPostingBodyData body : bodies) {
            jobPostingRepository.findByExternalId(body.externalId())
                    .ifPresentOrElse(
                            posting -> posting.updateRawContent(body.rawContent()),
                            () -> log.warn("공고 없어서 본문 저장 건너뜀: externalId={}", body.externalId())
                    );
        }
    }

    /** 변경 업데이트, 본문은 항상 확인 */
    private void updateIfChanged(JobPosting posting, JobPostingData data) {
        if (posting.isModified(data.modifiedAt())) {
            posting.update(data);
        }
        posting.updateRawContent(data.rawContent());
    }

    /** 회사 찾아서 있으면 저장, 없으면 경고 */
    private void create(JobPostingData data) {
        companyRepository.findBySaraminCompanyId(data.saraminCompanyId())
                .ifPresentOrElse(
                        company -> jobPostingRepository.save(toEntity(company, data)),
                        () -> log.warn("회사가 없어서 공고 수집 건너뜀 : externalId={}, saraminCompanyId={}"
                                , data.externalId(), data.saraminCompanyId())
                );
    }

    /** 새로 저장할때 변환 함수 , 엔티티에는 company가 있으니까 create에서 find로 찾아서 넘김 */
    private JobPosting toEntity(Company company, JobPostingData data) {
        return JobPosting.builder()
                .company(company)
                .externalId(data.externalId())
                .url(data.url())
                .title(data.title())
                .career(data.career())
                .minYears(data.minYears())
                .maxYears(data.maxYears())
                .region(data.region())
                .locationCodes(data.locationCodes())
                .jobCodes(data.jobCodes())
                .jobTypeCodes(data.jobTypeCodes())
                .industryCode(data.industryCode())
                .educationCode(data.educationCode())
                .keywords(data.keywords())
                .postedAt(data.postedAt())
                .deadline(data.deadline())
                .closeType(data.closeType())
                .rawContent(data.rawContent())
                .modifiedAt(data.modifiedAt())
                .build();
    }
}
