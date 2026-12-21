package com.careerfit.posting.service;

import java.time.Clock;
import java.time.Instant;

import com.careerfit.posting.repository.JobPostingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 마감일을 보고 공고 상태(open/closed)를 맞춘다 (2-03). 줄은 지우지 않는다 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JobPostingStatusService {

    private final JobPostingRepository jobPostings;
    private final Clock clock;

    @Transactional
    public void refresh() {
        Instant now = clock.instant();
        int closed = jobPostings.closeExpired(now);
        int reopened = jobPostings.reopenExtended(now);
        log.info("마감 처리 끝: 닫음 {}개, 다시 열었음 {}개", closed, reopened);
    }
}
