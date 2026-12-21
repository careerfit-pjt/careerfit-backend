package com.careerfit.resume.dto;

import com.careerfit.member.dto.StrictStringDeserializer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * API 명세 ResumeItemInput: 이력서 줄 한 개 (3-05).
 * type 은 resume_items.type CHECK 와 같은 다섯 가지. content 는 여러 줄일 수 있어서 줄바꿈은 허용하고,
 * PostgreSQL 이 저장하지 못하는 \u0000 만 막는다.
 */
public record ResumeItemInput(
        @NotNull(message = "줄 종류를 골라 주세요.")
        @Pattern(regexp = "career|project|skill|certificate|education",
                message = "줄 종류는 career, project, skill, certificate, education 중 하나예요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String type,

        @NotBlank(message = "내용을 입력해 주세요.")
        @CodePointLength(max = ResumeItemInput.CONTENT_MAX, message = "내용은 2,000자까지 쓸 수 있어요.")
        @Pattern(regexp = "[^\\x00]*", message = "내용에 쓸 수 없는 문자가 있어요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String content
) {

    public static final int CONTENT_MAX = 2000;
}
