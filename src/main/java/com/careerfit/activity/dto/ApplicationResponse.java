package com.careerfit.activity.dto;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Set;

import com.careerfit.activity.dto.ScrapResponse.CompanyRef;
import com.careerfit.activity.dto.ScrapResponse.PostingRef;
import com.careerfit.activity.entity.Application;
import com.careerfit.posting.entity.JobPosting;

/** 지원 기록 한 줄 (5-03). 추가 · 목록 · 수정 응답이 모두 같은 모양 */
public record ApplicationResponse(
        Long id,
        String stage,
        OffsetDateTime stageUpdatedAt,
        OffsetDateTime nextEventAt,
        boolean needsResultCheck,
        PostingRef jobPosting
) {
    private static final ZoneId RESPONSE_ZONE = ZoneId.of("Asia/Seoul");
    private static final Duration RESULT_CHECK_AFTER = Duration.ofDays(7);

    /** 결과를 기다리는 단계. 지원 전(planned)과 결과가 나온 뒤(passed · failed)에는 확인 표시를 안 띄운다 */
    private static final Set<String> WAITING_STAGES = Set.of("document", "test", "interview");

    public static ApplicationResponse of(Application application, Instant now) {
        boolean needsResultCheck = WAITING_STAGES.contains(application.getStage())
                && !application.getStageUpdatedAt().plus(RESULT_CHECK_AFTER).isAfter(now);
        JobPosting posting = application.getJobPosting();
        return new ApplicationResponse(
                application.getId(),
                application.getStage(),
                toSeoul(application.getStageUpdatedAt()),
                toSeoul(application.getNextEventAt()),
                needsResultCheck,
                new PostingRef(posting.getId(), posting.getTitle(), toSeoul(posting.getDeadline()), posting.getStatus(),
                        new CompanyRef(posting.getCompany().getId(), posting.getCompany().getName())));
    }

    private static OffsetDateTime toSeoul(Instant instant) {
        return instant == null ? null : instant.atZone(RESPONSE_ZONE).toOffsetDateTime();
    }
}
