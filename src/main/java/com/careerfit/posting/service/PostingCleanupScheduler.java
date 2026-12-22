package com.careerfit.posting.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 오래된 마감 공고 정리를 하루 1번 실행한다 (S-04). 2-03 마감 처리(매시 5분) 뒤에 돈다 */
@Component
@RequiredArgsConstructor
public class PostingCleanupScheduler {

    private final PostingCleanupService cleanupService;

    @Scheduled(cron = "${careerfit.posting-cleanup.cron}", zone = "Asia/Seoul")
    public void run() {
        cleanupService.run();
    }
}
