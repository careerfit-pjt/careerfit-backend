package com.careerfit.coverletter.dto;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import com.careerfit.coverletter.entity.CoverLetter;
import com.careerfit.posting.entity.JobPosting;

/** 자소서 상세. 만들기 , 수정 응답도 같은 형태 */
public record CoverLetterResponse(
        Long id,
        String title,
        String content,
        JobPostingRef jobPosting,
        PositionRef position,
        String feedback,
        OffsetDateTime feedbackAt,
        OffsetDateTime updatedAt,
        boolean feedbackOutdated
) {
    private static final ZoneId RESPONSE_ZONE = ZoneId.of("Asia/Seoul");

    /** 연결된 공고 (번호, 제목만) 보여주려고. 공통 자소서는 null */
    public record JobPostingRef(Long id, String title) {
        static JobPostingRef of(JobPosting posting) {
            return posting == null ? null : new JobPostingRef(posting.getId(), posting.getTitle());
        }
    }

    /** 첨삭 기준 부문 (6-05 가 고름). 첨삭 전이거나 부문이 지워졌으면 null */
    public record PositionRef(Long id, String name) {
    }

    /** @param position 첨삭 기준 부문. 없으면 null */
    public static CoverLetterResponse of(CoverLetter letter, PositionRef position) {
        boolean outdated = letter.getFeedbackAt() != null
                && letter.getFeedbackAt().isBefore(letter.getUpdatedAt());
        return new CoverLetterResponse(letter.getId(), letter.getTitle(), letter.getContent(),
                JobPostingRef.of(letter.getJobPosting()), position, letter.getFeedback(),
                toSeoul(letter.getFeedbackAt()), toSeoul(letter.getUpdatedAt()), outdated);
    }

    /**  Instant → 서울 시각 */
    static OffsetDateTime toSeoul(Instant instant) {
        return instant == null ? null : instant.atZone(RESPONSE_ZONE).toOffsetDateTime();
    }
}
