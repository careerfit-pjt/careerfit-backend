package com.careerfit.coverletter.dto;

import com.careerfit.member.dto.StrictStringDeserializer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.annotation.JsonDeserialize;

/** PATCH /cover-letters/{id}. 공고 연결은 못 바꿈 */
public record CoverLetterUpdateRequest(
        @Null(message = "공고 연결은 바꿀 수 없어요. 다른 공고용이라면 새로 만들어 주세요.")
        Long jobPostingId,

        @NotBlank(message = "제목을 입력해 주세요.")
        @CodePointLength(max = 255, message = "제목은 255자 이하여야 해요.")
        @Pattern(regexp = "[^\\x00]*", message = "제목에 사용할 수 없는 문자가 있어요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String title,

        @NotBlank(message = "내용을 입력해 주세요.")
        @CodePointLength(max = 20000, message = "내용은 20,000자 이하여야 해요.")
        @Pattern(regexp = "[^\\x00]*", message = "내용에 사용할 수 없는 문자가 있어요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String content
) {
}
