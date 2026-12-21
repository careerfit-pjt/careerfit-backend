package com.careerfit.coverletter.dto;

import java.time.OffsetDateTime;

import com.careerfit.coverletter.dto.CoverLetterResponse.JobPostingRef;
import com.careerfit.coverletter.entity.CoverLetter;

/** 자소서 목록 한 줄, 본문은 빼고 */
public record CoverLetterSummaryResponse(
        Long id,
        String title,
        JobPostingRef jobPosting,
        boolean hasFeedback,
        OffsetDateTime updatedAt
) {
    public static CoverLetterSummaryResponse of(CoverLetter letter) {
        return new CoverLetterSummaryResponse(letter.getId(), letter.getTitle(),
                JobPostingRef.of(letter.getJobPosting()), letter.getFeedback() != null,
                CoverLetterResponse.toSeoul(letter.getUpdatedAt()));
    }
}
