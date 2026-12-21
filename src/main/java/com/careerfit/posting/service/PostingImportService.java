package com.careerfit.posting.service;

import java.nio.file.Path;
import java.util.List;

import com.careerfit.posting.dto.CompanyData;
import com.careerfit.posting.dto.JobPostingData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 파일에서 읽은 기업, 공고를 저장한다. 공고가 기업을 찾아야 해서 기업 먼저 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostingImportService {

    private final PostingFileReader reader;
    private final CompanyService companyService;
    private final JobPostingSaveService jobPostingSaveService;
    private final JobPostingStatusService jobPostingStatusService;

    @Transactional
    public void importFrom(Path dir) {
        List<CompanyData> companies = reader.readCompanies(dir);
        List<JobPostingData> postings = reader.readPostings(dir);

        companyService.saveAll(companies);
        jobPostingSaveService.saveAll(postings);
        jobPostingStatusService.refresh();
        log.info("가져오기 끝: 기업 {}개, 공고 {}개", companies.size(), postings.size());
    }
}

