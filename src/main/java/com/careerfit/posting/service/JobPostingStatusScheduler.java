package com.careerfit.posting.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 마감 처리를 정해진 시각마다 실행한다 (2-03) */
@Component
@RequiredArgsConstructor
public class JobPostingStatusScheduler {

    private final JobPostingStatusService statusService;

    @Scheduled(cron = "${careerfit.posting-status.cron}", zone = "Asia/Seoul")
    public void refresh() {
        statusService.refresh();
    }
}
