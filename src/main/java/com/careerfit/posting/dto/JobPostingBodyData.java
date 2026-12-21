package com.careerfit.posting.dto;

/** 본문만 따로 들어올 때 */
public record JobPostingBodyData(
        String externalId,
        String rawContent
) {
}
