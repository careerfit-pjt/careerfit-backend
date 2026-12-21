package com.careerfit.resume.dto;

import java.util.List;

import com.careerfit.member.dto.StrictStringDeserializer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * POST /resumes/{id}/revisions 요청 (3-05).
 * - title: 선택. 없거나 빈칸이면 고친 이력서의 제목을 그대로 씀. 규칙은 업로드(2-08)와 같음 (100자, 제어 문자 X)
 * - items: 필수, 1~200줄. 새 버전의 줄 전체 (보낸 줄로 새로 만들고, 예전 버전의 줄은 건드리지 않음)
 */
public record ResumeRevisionRequest(
        @CodePointLength(max = ResumeRevisionRequest.TITLE_MAX, message = "제목은 100자까지 쓸 수 있어요.")
        @Pattern(regexp = "[^\\x00-\\x1F\\x7F-\\x9F]*", message = "제목에 쓸 수 없는 문자가 있어요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String title,

        @NotEmpty(message = "이력서 줄을 1개 이상 넣어 주세요.")
        @Size(max = ResumeRevisionRequest.ITEMS_MAX, message = "이력서 줄은 200개까지 넣을 수 있어요.")
        List<@NotNull(message = "이력서 줄을 확인해 주세요.") @Valid ResumeItemInput> items
) {

    public static final int TITLE_MAX = 100;
    public static final int ITEMS_MAX = 200;
}
